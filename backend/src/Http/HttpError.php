<?php

declare(strict_types=1);

namespace Shaftoli\Http;

use RuntimeException;

/** Thrown anywhere in a request to answer with an error status and a machine-readable code. */
final class HttpError extends RuntimeException
{
    /** @param array<string, string> $fields  Per-field validation messages */
    public function __construct(
        public readonly int $status,
        public readonly string $errorCode,
        string $message,
        public readonly array $fields = [],
    ) {
        parent::__construct($message);
    }

    public static function badRequest(string $message, string $code = 'bad_request'): self
    {
        return new self(400, $code, $message);
    }

    /** @param array<string, string> $fields */
    public static function validation(array $fields): self
    {
        return new self(422, 'validation_failed', 'Some fields are not valid.', $fields);
    }

    public static function unauthorized(string $message = 'Please sign in.'): self
    {
        return new self(401, 'unauthorized', $message);
    }

    public static function forbidden(string $message = 'You are not allowed to do this.'): self
    {
        return new self(403, 'forbidden', $message);
    }

    public static function notFound(string $message = 'Not found.'): self
    {
        return new self(404, 'not_found', $message);
    }

    public static function conflict(string $code, string $message): self
    {
        return new self(409, $code, $message);
    }

    public function toResponse(): Response
    {
        $extra = $this->fields === [] ? [] : ['fields' => $this->fields];
        return Response::error($this->status, $this->errorCode, $this->getMessage(), $extra);
    }
}
