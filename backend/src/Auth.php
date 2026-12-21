<?php

declare(strict_types=1);

namespace Shaftoli;

use Shaftoli\Http\HttpError;
use Shaftoli\Http\Request;
use Shaftoli\Support\Tokens;

/** Bearer-token sessions and simple rate limits. */
final class Auth
{
    public const JOB_HUNTER = 'job_hunter';
    public const RECRUITER = 'recruiter';

    public function __construct(private Database $db, private Config $config)
    {
    }

    /** Creates a session and returns the token the app sends as "Authorization: Bearer ...". */
    public function issueToken(int $userId): string
    {
        $token = Tokens::generate();
        $this->db->insert('auth_tokens', [
            'user_id' => $userId,
            'token_hash' => Tokens::hash($token),
            'expires_at' => Tokens::utc('+' . $this->config->int('TOKEN_TTL_DAYS', 90) . ' days'),
        ]);
        return $token;
    }

    /** @return array<string, mixed> The signed-in user's row */
    public function user(Request $request): array
    {
        $token = $request->bearerToken();
        if ($token === null) {
            throw HttpError::unauthorized();
        }
        $user = $this->db->one(
            'SELECT u.*, t.id AS token_id FROM auth_tokens t JOIN users u ON u.id = t.user_id
              WHERE t.token_hash = ? AND t.expires_at > UTC_TIMESTAMP()',
            [Tokens::hash($token)]
        );
        if ($user === null) {
            throw HttpError::unauthorized('Your session has ended. Please sign in again.');
        }
        return $user;
    }

    /** @return array<string, mixed> */
    public function requireRole(Request $request, string $role): array
    {
        $user = $this->user($request);
        if ($user['role'] !== $role) {
            throw HttpError::forbidden(
                $role === self::RECRUITER ? 'Only recruiters can do this.' : 'Only job seekers can do this.'
            );
        }
        return $user;
    }

    public function revoke(Request $request): void
    {
        $token = $request->bearerToken();
        if ($token !== null) {
            $this->db->run('DELETE FROM auth_tokens WHERE token_hash = ?', [Tokens::hash($token)]);
        }
    }

    /** Ends every session of a user, for example after a password reset. */
    public function revokeAll(int $userId): void
    {
        $this->db->run('DELETE FROM auth_tokens WHERE user_id = ?', [$userId]);
    }

    /** True when $bucket was hit $max times or more within the last $minutes. */
    public function tooManyAttempts(string $bucket, int $max, int $minutes): bool
    {
        $count = (int) $this->db->value(
            'SELECT COUNT(*) FROM rate_limits WHERE bucket = ? AND created_at > ?',
            [$bucket, Tokens::utc("-$minutes minutes")]
        );
        return $count >= $max;
    }

    public function hit(string $bucket): void
    {
        $this->db->insert('rate_limits', ['bucket' => mb_substr($bucket, 0, 255)]);
        if (random_int(1, 50) === 1) {
            $this->db->run('DELETE FROM rate_limits WHERE created_at < ?', [Tokens::utc('-1 day')]);
        }
    }

    public function clearAttempts(string $bucket): void
    {
        $this->db->run('DELETE FROM rate_limits WHERE bucket = ?', [$bucket]);
    }
}
