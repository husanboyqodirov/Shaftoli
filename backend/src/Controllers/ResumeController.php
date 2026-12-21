<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Auth;
use Shaftoli\Http\HttpError;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Presenter;
use Shaftoli\Support\Tokens;

/**
 * A job seeker's resume, as one PDF. Files are kept outside the public folder and are only
 * served to their owner and to recruiters who received an application from them.
 */
final class ResumeController extends Controller
{
    public function upload(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $maxBytes = $this->app->config->int('RESUME_MAX_BYTES', 5 * 1024 * 1024);
        $file = $request->files['resume'] ?? null;

        if (!is_array($file) || ($file['error'] ?? UPLOAD_ERR_NO_FILE) === UPLOAD_ERR_NO_FILE) {
            throw HttpError::validation(['resume' => 'Choose a PDF file to upload.']);
        }
        $error = (int) $file['error'];
        if ($error === UPLOAD_ERR_INI_SIZE || $error === UPLOAD_ERR_FORM_SIZE || (int) $file['size'] > $maxBytes) {
            throw new HttpError(413, 'file_too_large', 'The file is too large. The limit is ' . intdiv($maxBytes, 1024 * 1024) . ' MB.');
        }
        if ($error !== UPLOAD_ERR_OK || !$this->isUpload((string) $file['tmp_name'])) {
            throw HttpError::badRequest('The upload did not finish. Please try again.', 'upload_failed');
        }
        $tmp = (string) $file['tmp_name'];
        $head = (string) file_get_contents($tmp, false, null, 0, 5);
        $mime = (new \finfo(FILEINFO_MIME_TYPE))->file($tmp);
        if ($head !== '%PDF-' || $mime !== 'application/pdf') {
            throw new HttpError(415, 'not_a_pdf', 'Only PDF files can be uploaded.');
        }

        $dir = $this->app->config->storagePath('resumes/' . (int) $user['id']);
        if (!is_dir($dir) && !mkdir($dir, 0770, true) && !is_dir($dir)) {
            throw new \RuntimeException('Cannot create ' . $dir);
        }
        $relative = 'resumes/' . (int) $user['id'] . '/' . bin2hex(random_bytes(16)) . '.pdf';
        $target = $this->app->config->storagePath($relative);
        if (!$this->moveUpload($tmp, $target)) {
            throw new \RuntimeException('Cannot save the uploaded resume.');
        }
        @chmod($target, 0640);

        $name = self::cleanName((string) ($file['name'] ?? ''));
        $old = $this->db->value('SELECT resume_path FROM job_hunter_profiles WHERE user_id = ?', [$user['id']]);
        $this->db->run(
            'UPDATE job_hunter_profiles SET resume_path = ?, resume_name = ?, resume_size = ?, resume_uploaded_at = ? WHERE user_id = ?',
            [$relative, $name, filesize($target), Tokens::utc(), $user['id']]
        );
        if (is_string($old) && $old !== '') {
            @unlink($this->app->config->storagePath($old));
        }

        $profile = $this->db->one('SELECT * FROM job_hunter_profiles WHERE user_id = ?', [$user['id']]);
        return Response::json(['resume' => Presenter::resume($profile)], 201);
    }

    public function delete(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $old = $this->db->value('SELECT resume_path FROM job_hunter_profiles WHERE user_id = ?', [$user['id']]);
        $this->db->run(
            'UPDATE job_hunter_profiles SET resume_path = NULL, resume_name = NULL, resume_size = NULL, resume_uploaded_at = NULL WHERE user_id = ?',
            [$user['id']]
        );
        if (is_string($old) && $old !== '') {
            @unlink($this->app->config->storagePath($old));
        }
        return Response::noContent();
    }

    /** GET /users/{id}/resume */
    public function download(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $ownerId = $request->intParam('id');
        $allowed = $ownerId === (int) $user['id'] || (
            $user['role'] === Auth::RECRUITER
            && $this->db->value(
                'SELECT 1 FROM applications WHERE applicant_id = ? AND recruiter_id = ? LIMIT 1',
                [$ownerId, $user['id']]
            ) !== null
        );
        $profile = $allowed
            ? $this->db->one('SELECT resume_path, resume_name FROM job_hunter_profiles WHERE user_id = ?', [$ownerId])
            : null;
        $path = $profile === null || empty($profile['resume_path'])
            ? null
            : $this->app->config->storagePath((string) $profile['resume_path']);
        if ($path === null || !is_file($path)) {
            throw HttpError::notFound('No resume uploaded.');
        }
        return Response::file($path, 'application/pdf', (string) $profile['resume_name']);
    }

    public static function cleanName(string $name): string
    {
        $name = preg_replace('/[^\pL\pN._ -]/u', '_', basename($name)) ?? '';
        $name = trim(mb_substr($name, 0, 180), ' ._');
        if ($name === '') {
            $name = 'resume';
        }
        return str_ends_with(mb_strtolower($name), '.pdf') ? $name : $name . '.pdf';
    }

    private function isUpload(string $tmp): bool
    {
        // The test suite passes ordinary files; real requests must come from PHP's upload handling.
        return is_uploaded_file($tmp) || ($this->app->config->get('APP_ENV') === 'testing' && is_file($tmp));
    }

    private function moveUpload(string $tmp, string $target): bool
    {
        return is_uploaded_file($tmp) ? move_uploaded_file($tmp, $target) : copy($tmp, $target);
    }
}
