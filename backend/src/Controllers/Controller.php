<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\App;
use Shaftoli\Database;
use Shaftoli\Http\HttpError;

abstract class Controller
{
    protected Database $db;

    public function __construct(protected App $app)
    {
        $this->db = $app->db;
    }

    /** @return array<string, mixed> */
    protected function findJob(int $id): array
    {
        $job = $id > 0 ? $this->db->one('SELECT * FROM jobs WHERE id = ?', [$id]) : null;
        if ($job === null) {
            throw HttpError::notFound('This vacancy was removed.');
        }
        return $job;
    }

    /**
     * Loads an application that the user takes part in, as applicant or as recruiter.
     *
     * @return array<string, mixed>
     */
    protected function findApplicationFor(int $id, array $user): array
    {
        $row = $id > 0 ? $this->db->one(
            'SELECT a.*, j.title AS job_title, j.company
               FROM applications a JOIN jobs j ON j.id = a.job_id
              WHERE a.id = ?',
            [$id]
        ) : null;
        $userId = (int) $user['id'];
        // Someone else's application looks the same as one that doesn't exist.
        if ($row === null || ((int) $row['applicant_id'] !== $userId && (int) $row['recruiter_id'] !== $userId)) {
            throw HttpError::notFound('Application not found.');
        }
        return $row;
    }

    /** Display name of any user, from their profile. */
    protected function displayName(int $userId): string
    {
        $name = $this->db->value(
            'SELECT COALESCE(h.name, r.name) FROM users u
               LEFT JOIN job_hunter_profiles h ON h.user_id = u.id
               LEFT JOIN recruiter_profiles r ON r.user_id = u.id
              WHERE u.id = ?',
            [$userId]
        );
        return is_string($name) && $name !== '' ? $name : 'Shaftoli';
    }
}
