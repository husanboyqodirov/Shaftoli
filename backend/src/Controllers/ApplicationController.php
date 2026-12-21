<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use PDOException;
use Shaftoli\Auth;
use Shaftoli\Http\HttpError;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Presenter;
use Shaftoli\Push\Notifier;
use Shaftoli\Support\Tokens;
use Shaftoli\Support\Validator;

/**
 * Applying for a vacancy and following where the application stands.
 *
 * An application moves forward through Applied, Reviewed, Interview and Offer. The recruiter can
 * skip steps, and can reject it at any point before an offer. Offer and Rejected are final.
 */
final class ApplicationController extends Controller
{
    public const STEPS = ['applied', 'reviewed', 'interview', 'offer'];
    public const REJECTED = 'rejected';

    private const STATUS_TITLES = [
        'applied' => 'Applied',
        'reviewed' => 'Your application was reviewed',
        'interview' => 'You are invited to an interview',
        'offer' => 'You got an offer!',
        'rejected' => 'Application update',
    ];

    public function apply(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $job = $this->findJob($request->intParam('id'));
        if ($job['deadline'] !== null && $job['deadline'] < gmdate('Y-m-d', time() - 86400)) {
            throw HttpError::conflict('deadline_passed', 'The deadline for this vacancy has passed.');
        }

        $name = $request->string('applicant_name');
        $email = $request->string('email');
        $phone = $request->string('phone');
        $gender = $request->string('gender');
        $v = new Validator();
        $v->name('applicant_name', $name);
        $v->email('email', $email);
        $v->phone('phone', $phone);
        $v->oneOf('gender', $gender, ['Male', 'Female'], optional: true);
        $v->maxLength('education', $request->string('education'), Validator::MAX_TEXT_LENGTH);
        $v->maxLength('skills', $request->string('skills'), Validator::MAX_TEXT_LENGTH);
        $v->maxLength('experience', $request->string('experience'), 80);
        $v->check();

        try {
            $id = $this->db->transaction(function () use ($user, $job, $name, $email, $phone, $gender, $request) {
                $id = $this->db->insert('applications', [
                    'job_id' => (int) $job['id'],
                    'applicant_id' => (int) $user['id'],
                    'recruiter_id' => (int) $job['recruiter_id'],
                    'applicant_name' => $name,
                    'gender' => $gender,
                    'education' => $request->string('education'),
                    'skills' => $request->string('skills'),
                    'email' => $email,
                    'phone' => $phone,
                    'experience' => $request->string('experience'),
                    'status' => 'applied',
                ]);
                $this->db->insert('application_status_history', [
                    'application_id' => $id, 'status' => 'applied', 'changed_by' => (int) $user['id'],
                ]);
                return $id;
            });
        } catch (PDOException $e) {
            // The unique key on (job, applicant) stops double taps and repeat applications.
            if (($e->errorInfo[1] ?? 0) === 1062) {
                throw HttpError::conflict('already_applied', 'You have already applied for this vacancy.');
            }
            throw $e;
        }

        $this->app->notifier->notify(
            (int) $job['recruiter_id'],
            Notifier::NEW_APPLICATION,
            'New applicant: ' . $name,
            'Applied for ' . $job['title'],
            ['application_id' => $id, 'job_id' => (int) $job['id']]
        );

        return Response::json(['application' => Presenter::application($this->load($id, $user))], 201);
    }

    /** GET /applications[?job_id=]: a job seeker's own, or those sent to a recruiter's vacancies. */
    public function index(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $column = $user['role'] === Auth::JOB_HUNTER ? 'applicant_id' : 'recruiter_id';
        $params = ['me' => (int) $user['id']];
        $where = "a.$column = :me";
        $jobId = (int) $request->query('job_id');
        if ($jobId > 0) {
            $where .= ' AND a.job_id = :job';
            $params['job'] = $jobId;
        }
        $rows = $this->db->all(
            'SELECT a.*, j.title AS job_title, j.company, ' . self::unreadSql($params) . ' AS unread_count
               FROM applications a JOIN jobs j ON j.id = a.job_id
              WHERE ' . $where . ' ORDER BY a.created_at DESC, a.id DESC',
            $params
        );
        return Response::json(['applications' => array_map([Presenter::class, 'application'], $rows)]);
    }

    /** One application with its status history, the applicant's profile and the company's. */
    public function show(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $application = $this->load($request->intParam('id'), $user);

        $history = $this->db->all(
            'SELECT status, created_at FROM application_status_history WHERE application_id = ? ORDER BY id',
            [$application['id']]
        );
        $hunter = $this->db->one('SELECT * FROM job_hunter_profiles WHERE user_id = ?', [$application['applicant_id']]);
        $recruiter = $this->db->one('SELECT * FROM recruiter_profiles WHERE user_id = ?', [$application['recruiter_id']]);

        return Response::json([
            'application' => Presenter::application($application),
            'history' => array_map(fn ($h) => [
                'status' => $h['status'],
                'created_at' => Tokens::iso($h['created_at']),
            ], $history),
            'applicant_profile' => $hunter === null ? null : Presenter::hunterProfile($hunter),
            'recruiter_profile' => $recruiter === null ? null : Presenter::recruiterProfile($recruiter),
        ]);
    }

    /** PATCH /applications/{id} {"status": "reviewed"}: recruiter only. */
    public function updateStatus(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::RECRUITER);
        $application = $this->load($request->intParam('id'), $user);
        if ((int) $application['recruiter_id'] !== (int) $user['id']) {
            throw HttpError::notFound('Application not found.');
        }

        $status = $request->string('status');
        $current = (string) $application['status'];
        $v = new Validator();
        $v->oneOf('status', $status, [...self::STEPS, self::REJECTED]);
        $v->check();

        if ($status === $current) {
            return Response::json(['application' => Presenter::application($application)]);
        }
        if (!self::canMove($current, $status)) {
            throw HttpError::conflict(
                'invalid_status_change',
                in_array($current, ['offer', self::REJECTED], true)
                    ? 'This application is already decided.'
                    : 'An application can only move forward.'
            );
        }

        $this->db->transaction(function () use ($application, $status, $user) {
            $this->db->run('UPDATE applications SET status = ? WHERE id = ?', [$status, $application['id']]);
            $this->db->insert('application_status_history', [
                'application_id' => (int) $application['id'], 'status' => $status, 'changed_by' => (int) $user['id'],
            ]);
        });

        $body = $status === self::REJECTED
            ? $application['company'] . ' decided not to continue with your application for ' . $application['job_title'] . '.'
            : $application['job_title'] . ' at ' . $application['company'];
        $this->app->notifier->notify(
            (int) $application['applicant_id'],
            Notifier::STATUS_CHANGED,
            self::STATUS_TITLES[$status],
            $body,
            ['application_id' => (int) $application['id'], 'status' => $status]
        );

        return Response::json(['application' => Presenter::application($this->load((int) $application['id'], $user))]);
    }

    public static function canMove(string $from, string $to): bool
    {
        $fromStep = array_search($from, self::STEPS, true);
        if ($fromStep === false || $from === 'offer') {
            return false;
        }
        if ($to === self::REJECTED) {
            return true;
        }
        $toStep = array_search($to, self::STEPS, true);
        return $toStep !== false && $toStep > $fromStep;
    }

    /** Messages from the other side that the viewer hasn't read yet. Adds its parameters to $params. */
    public static function unreadSql(array &$params): string
    {
        $params['viewer_a'] = $params['me'];
        $params['viewer_b'] = $params['me'];
        return '(SELECT COUNT(*) FROM messages m WHERE m.application_id = a.id AND m.sender_id <> :viewer_a
                   AND m.id > COALESCE((SELECT r.last_read_message_id FROM message_reads r
                                         WHERE r.application_id = a.id AND r.user_id = :viewer_b), 0))';
    }

    private function load(int $id, array $user): array
    {
        return $this->findApplicationFor($id, $user);
    }
}
