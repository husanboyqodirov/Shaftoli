<?php

declare(strict_types=1);

namespace Shaftoli\Push;

use Shaftoli\Database;
use Shaftoli\Support\Tokens;

/**
 * Queues push notifications for every device a user has signed in on, and sends what is due.
 * Queuing happens inside the request; sending happens after the response has gone out
 * (or from cli/send-push.php), so a slow push service never slows the app down.
 */
final class Notifier
{
    public const NEW_APPLICATION = 'new_application';
    public const STATUS_CHANGED = 'status_changed';
    public const NEW_MESSAGE = 'new_message';
    public const JOB_ALERT = 'job_alert';

    private const MAX_ATTEMPTS = 5;

    public function __construct(private Database $db, private PushSender $sender)
    {
    }

    /**
     * @param array<string, string|int> $data  Extra fields the app needs to open the right screen
     */
    public function notify(int $userId, string $type, string $title, string $body, array $data = []): void
    {
        $payload = json_encode(
            ['type' => $type, 'title' => $title, 'body' => mb_substr($body, 0, 200)] + array_map('strval', $data),
            JSON_UNESCAPED_UNICODE
        );
        $this->db->run(
            'INSERT INTO push_outbox (device_id, payload) SELECT id, :payload FROM devices WHERE user_id = :user',
            ['payload' => $payload, 'user' => $userId]
        );
    }

    /** Sends queued pushes that are due. Returns how many were sent. */
    public function flush(int $limit = 100): int
    {
        $rows = $this->db->all(
            'SELECT o.id, o.payload, o.attempts, d.id AS device_id, d.token
               FROM push_outbox o JOIN devices d ON d.id = o.device_id
              WHERE o.sent_at IS NULL AND o.failed_at IS NULL AND o.next_attempt_at <= UTC_TIMESTAMP()
              ORDER BY o.id LIMIT ' . max(1, $limit)
        );
        $sent = 0;
        foreach ($rows as $row) {
            $data = json_decode((string) $row['payload'], true) ?: [];
            [$result, $error] = $this->sender->send((string) $row['token'], $data);
            if ($result === PushSender::OK) {
                $this->db->run('UPDATE push_outbox SET sent_at = UTC_TIMESTAMP(), attempts = attempts + 1 WHERE id = ?', [$row['id']]);
                $sent++;
            } elseif ($result === PushSender::INVALID_TOKEN) {
                // The app is gone from that phone. Deleting the device also drops its queued pushes.
                $this->db->run('DELETE FROM devices WHERE id = ?', [$row['device_id']]);
            } else {
                $attempts = (int) $row['attempts'] + 1;
                $this->db->run(
                    'UPDATE push_outbox SET attempts = :attempts, last_error = :error,
                            next_attempt_at = :next, failed_at = :failed WHERE id = :id',
                    [
                        'attempts' => $attempts,
                        'error' => mb_substr($error, 0, 500),
                        'next' => Tokens::utc('+' . (2 ** $attempts) . ' minutes'),
                        'failed' => $attempts >= self::MAX_ATTEMPTS ? Tokens::utc() : null,
                        'id' => $row['id'],
                    ]
                );
            }
        }
        // Keep the queue small: sent and given-up rows are only useful for a few days.
        $this->db->run(
            'DELETE FROM push_outbox WHERE (sent_at IS NOT NULL OR failed_at IS NOT NULL) AND created_at < ?',
            [Tokens::utc('-7 days')]
        );
        return $sent;
    }
}
