<?php

declare(strict_types=1);

namespace Shaftoli\Http;

/** One incoming HTTP request. Built from PHP's globals in production, or directly in tests. */
final class Request
{
    /** Route parameters such as {id}, filled in by the router. */
    public array $params = [];

    /**
     * @param array<string, string> $query
     * @param array<string, mixed> $body  Decoded JSON body, or form fields
     * @param array<string, string> $headers  Lower-case header names
     * @param array<string, array<string, mixed>> $files  Entries shaped like $_FILES
     */
    public function __construct(
        public readonly string $method,
        public readonly string $path,
        public readonly array $query = [],
        public readonly array $body = [],
        public readonly array $headers = [],
        public readonly array $files = [],
        public readonly string $ip = '127.0.0.1',
        public readonly bool $invalidJson = false,
    ) {
    }

    public static function fromGlobals(): self
    {
        $method = strtoupper($_SERVER['REQUEST_METHOD'] ?? 'GET');
        $path = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH) ?: '/';

        $headers = [];
        foreach ($_SERVER as $key => $value) {
            if (str_starts_with($key, 'HTTP_')) {
                $headers[strtolower(str_replace('_', '-', substr($key, 5)))] = (string) $value;
            }
        }
        if (isset($_SERVER['CONTENT_TYPE'])) {
            $headers['content-type'] = (string) $_SERVER['CONTENT_TYPE'];
        }
        // Some Apache setups hide the Authorization header unless it is passed through explicitly.
        if (!isset($headers['authorization']) && isset($_SERVER['REDIRECT_HTTP_AUTHORIZATION'])) {
            $headers['authorization'] = (string) $_SERVER['REDIRECT_HTTP_AUTHORIZATION'];
        }

        $body = [];
        $invalidJson = false;
        $contentType = $headers['content-type'] ?? '';
        if (str_contains($contentType, 'application/json')) {
            $raw = file_get_contents('php://input') ?: '';
            if ($raw !== '') {
                $decoded = json_decode($raw, true);
                if (is_array($decoded)) {
                    $body = $decoded;
                } else {
                    $invalidJson = true;
                }
            }
        } else {
            $body = $_POST;
        }

        return new self(
            $method,
            $path,
            array_map('strval', array_filter($_GET, 'is_scalar')),
            $body,
            $headers,
            $_FILES,
            (string) ($_SERVER['REMOTE_ADDR'] ?? ''),
            $invalidJson,
        );
    }

    public function header(string $name): string
    {
        return $this->headers[strtolower($name)] ?? '';
    }

    public function bearerToken(): ?string
    {
        if (preg_match('/^Bearer\s+(\S+)$/i', $this->header('authorization'), $m)) {
            return $m[1];
        }
        return null;
    }

    /** A text field from the body, trimmed. Non-text values count as missing. */
    public function string(string $key, string $default = ''): string
    {
        $value = $this->body[$key] ?? null;
        if (is_string($value)) {
            return trim($value);
        }
        if (is_int($value) || is_float($value)) {
            return (string) $value;
        }
        return $default;
    }

    public function has(string $key): bool
    {
        return array_key_exists($key, $this->body);
    }

    public function query(string $key, string $default = ''): string
    {
        return trim($this->query[$key] ?? $default);
    }

    public function param(string $key): string
    {
        return (string) ($this->params[$key] ?? '');
    }

    public function intParam(string $key): int
    {
        $value = $this->param($key);
        return ctype_digit($value) ? (int) $value : 0;
    }
}
