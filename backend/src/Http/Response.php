<?php

declare(strict_types=1);

namespace Shaftoli\Http;

/** An HTTP response. A file response streams from disk instead of holding the bytes. */
final class Response
{
    /** @param array<string, string> $headers */
    public function __construct(
        public readonly int $status = 200,
        public readonly string $body = '',
        public array $headers = [],
        public readonly ?string $filePath = null,
    ) {
    }

    public static function json(mixed $data, int $status = 200): self
    {
        $body = json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES | JSON_THROW_ON_ERROR);
        return new self($status, $body, ['Content-Type' => 'application/json; charset=utf-8']);
    }

    public static function noContent(): self
    {
        return new self(204);
    }

    public static function html(string $html, int $status = 200): self
    {
        return new self($status, $html, [
            'Content-Type' => 'text/html; charset=utf-8',
            'Content-Security-Policy' => "default-src 'none'; style-src 'unsafe-inline'; form-action 'self'",
        ]);
    }

    public static function error(int $status, string $code, string $message, array $extra = []): self
    {
        return self::json(['error' => ['code' => $code, 'message' => $message] + $extra], $status);
    }

    public static function file(string $path, string $contentType, string $downloadName): self
    {
        $safeName = preg_replace('/[^A-Za-z0-9._ -]/', '_', $downloadName) ?: 'file';
        return new self(200, '', [
            'Content-Type' => $contentType,
            'Content-Length' => (string) filesize($path),
            'Content-Disposition' => 'inline; filename="' . $safeName . '"',
            'Cache-Control' => 'private, no-store',
        ], $path);
    }

    /** The body as decoded JSON. Used by tests. */
    public function data(): array
    {
        $decoded = json_decode($this->body, true);
        return is_array($decoded) ? $decoded : [];
    }

    public function send(): void
    {
        http_response_code($this->status);
        $headers = $this->headers + ['X-Content-Type-Options' => 'nosniff'];
        foreach ($headers as $name => $value) {
            header($name . ': ' . $value);
        }
        if ($this->filePath !== null) {
            readfile($this->filePath);
        } else {
            echo $this->body;
        }
    }
}
