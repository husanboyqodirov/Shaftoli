<?php

declare(strict_types=1);

namespace Shaftoli\Support;

use Shaftoli\Http\HttpError;

/**
 * Collects field errors and throws one 422 response with all of them.
 * The rules match the app's Validation.kt, so the server never accepts what the app would refuse.
 */
final class Validator
{
    public const MAX_NAME_LENGTH = 80;
    public const MAX_TEXT_LENGTH = 2000;
    public const MIN_PASSWORD_LENGTH = 8;

    private const EMAIL = '/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/';
    private const PHONE = '/^\+?[0-9 ()-]{7,20}$/';
    private const URL = '#^(https?://)?[A-Za-z0-9.-]+\.[A-Za-z]{2,}(/\S*)?$#';

    /** @var array<string, string> */
    private array $errors = [];

    public function add(string $field, string $message): void
    {
        $this->errors[$field] ??= $message;
    }

    public function name(string $field, string $value): void
    {
        if ($value === '') {
            $this->add($field, 'Please enter a name.');
        } elseif (mb_strlen($value) > self::MAX_NAME_LENGTH) {
            $this->add($field, 'Use at most ' . self::MAX_NAME_LENGTH . ' characters.');
        }
    }

    public function required(string $field, string $value, int $max = self::MAX_NAME_LENGTH): void
    {
        if ($value === '') {
            $this->add($field, 'This field is required.');
        } else {
            $this->maxLength($field, $value, $max);
        }
    }

    public function email(string $field, string $value, bool $optional = false): void
    {
        if ($optional && $value === '') {
            return;
        }
        if (!preg_match(self::EMAIL, $value) || strlen($value) > 190) {
            $this->add($field, 'Please enter a valid email address.');
        }
    }

    public function phone(string $field, string $value): void
    {
        if ($value !== '' && !preg_match(self::PHONE, $value)) {
            $this->add($field, 'Please enter a valid phone number.');
        }
    }

    public function website(string $field, string $value): void
    {
        if ($value !== '' && (!preg_match(self::URL, $value) || strlen($value) > 255)) {
            $this->add($field, 'Please enter a valid web address.');
        }
    }

    /** At least 8 characters with at least one letter and one digit. */
    public function password(string $field, string $value): void
    {
        if (
            mb_strlen($value) < self::MIN_PASSWORD_LENGTH
            || !preg_match('/\pL/u', $value)
            || !preg_match('/\d/', $value)
            || strlen($value) > 200
        ) {
            $this->add($field, 'Use at least 8 characters with a letter and a number.');
        }
    }

    public function maxLength(string $field, string $value, int $max): void
    {
        if (mb_strlen($value) > $max) {
            $this->add($field, "Use at most $max characters.");
        }
    }

    /** @param list<string> $allowed */
    public function oneOf(string $field, string $value, array $allowed, bool $optional = false): void
    {
        if ($optional && $value === '') {
            return;
        }
        if (!in_array($value, $allowed, true)) {
            $this->add($field, 'Choose one of: ' . implode(', ', $allowed) . '.');
        }
    }

    /** A time such as 09:30, or empty. */
    public function time(string $field, string $value): void
    {
        if ($value !== '' && !preg_match('/^([01]\d|2[0-3]):[0-5]\d$/', $value)) {
            $this->add($field, 'Use the format HH:MM.');
        }
    }

    /** A date such as 2026-12-31, or empty. */
    public function date(string $field, string $value): void
    {
        if ($value === '') {
            return;
        }
        $date = \DateTimeImmutable::createFromFormat('!Y-m-d', $value);
        if ($date === false || $date->format('Y-m-d') !== $value) {
            $this->add($field, 'Use the format YYYY-MM-DD.');
        }
    }

    /** Parses an amount such as "4500" or "4,500.50". Returns null for empty, false for invalid. */
    public static function parseMoney(string $value): float|false|null
    {
        $value = str_replace([',', ' '], '', trim($value));
        if ($value === '') {
            return null;
        }
        if (!preg_match('/^\d{1,10}(\.\d{1,2})?$/', $value)) {
            return false;
        }
        return (float) $value;
    }

    public function money(string $field, string $value): ?float
    {
        $parsed = self::parseMoney($value);
        if ($parsed === false) {
            $this->add($field, 'Please enter a positive amount.');
            return null;
        }
        return $parsed;
    }

    public function check(): void
    {
        if ($this->errors !== []) {
            throw HttpError::validation($this->errors);
        }
    }
}
