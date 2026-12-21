<?php

declare(strict_types=1);

namespace Shaftoli;

use Shaftoli\Push\Notifier;

/** Tells job seekers about a new vacancy that matches one of their saved searches. */
final class JobAlerts
{
    public function __construct(private Database $db, private Notifier $notifier)
    {
    }

    /** Returns the ids of the saved searches that matched. */
    public function dispatch(int $jobId): array
    {
        $job = $this->db->one('SELECT title, company FROM jobs WHERE id = ?', [$jobId]);
        if ($job === null) {
            return [];
        }
        $searches = $this->db->all(
            "SELECT s.* FROM saved_searches s JOIN users u ON u.id = s.user_id
              WHERE s.notify = 1 AND u.role = 'job_hunter'"
        );
        $matched = [];
        $alertedUsers = [];
        foreach ($searches as $search) {
            [$where, $params] = JobSearch::fromSavedSearch($search)->conditions();
            $where[] = 'j.id = :job_id';
            $params['job_id'] = $jobId;
            if ($this->db->value('SELECT 1 FROM jobs j WHERE ' . implode(' AND ', $where), $params) === null) {
                continue;
            }
            $inserted = $this->db->run(
                'INSERT IGNORE INTO job_alert_deliveries (saved_search_id, job_id) VALUES (?, ?)',
                [$search['id'], $jobId]
            )->rowCount();
            if ($inserted === 0) {
                continue;
            }
            $matched[] = (int) $search['id'];
            $this->db->run('UPDATE saved_searches SET last_notified_at = UTC_TIMESTAMP() WHERE id = ?', [$search['id']]);
            $userId = (int) $search['user_id'];
            // One alert per person per vacancy, even when several of their searches match it.
            if (isset($alertedUsers[$userId])) {
                continue;
            }
            $alertedUsers[$userId] = true;
            $this->notifier->notify(
                $userId,
                Notifier::JOB_ALERT,
                'New job: ' . $job['title'],
                $job['company'] . ' · matches “' . $search['name'] . '”',
                ['job_id' => $jobId, 'saved_search_id' => (int) $search['id']]
            );
        }
        return $matched;
    }
}
