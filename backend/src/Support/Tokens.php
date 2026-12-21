<?php

declare(strict_types=1);

namespace Shaftoli\Support;

/** Random tokens. Only their SHA-256 hash is ever stored, so a leaked database can't sign anyone in. */
final class Tokens
{
    public static function generate(): string
    {
        return rtrim(strtr(base64_encode(random_bytes(32)), '+/', '-_'), '=');
    }

    public static function hash(string $token): string
    {
        return hash('sha256', $token);
    }

    /** UTC time formatted for MySQL DATETIME columns. */
    public static function utc(string $modify = 'now'): string
    {
        return (new \DateTimeImmutable($modify, new \DateTimeZone('UTC')))->format('Y-m-d H:i:s');
    }

    /** A MySQL DATETIME (UTC) as ISO 8601, e.g. 2026-12-21T09:30:00Z. */
    public static function iso(?string $datetime): ?string
    {
        if ($datetime === null || $datetime === '') {
            return null;
        }
        return (new \DateTimeImmutable($datetime, new \DateTimeZone('UTC')))->format('Y-m-d\TH:i:s\Z');
    }
}
