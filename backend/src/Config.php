<?php

declare(strict_types=1);

namespace Shaftoli;

/**
 * Settings read from the environment, or from a .env file next to composer.json.
 * Every value has a safe default for local development except the database password.
 */
final class Config
{
    /** @param array<string, string> $values */
    private function __construct(private array $values)
    {
    }

    /** Loads .env (if present) and lets real environment variables override it. */
    public static function load(string $baseDir, array $overrides = []): self
    {
        $values = [];
        $envFile = $baseDir . '/.env';
        if (is_file($envFile)) {
            foreach (file($envFile, FILE_IGNORE_NEW_LINES | FILE_SKIP_EMPTY_LINES) ?: [] as $line) {
                $line = trim($line);
                if ($line === '' || str_starts_with($line, '#') || !str_contains($line, '=')) {
                    continue;
                }
                [$key, $value] = array_map('trim', explode('=', $line, 2));
                if (strlen($value) >= 2 && ($value[0] === '"' || $value[0] === "'") && $value[-1] === $value[0]) {
                    $value = substr($value, 1, -1);
                }
                $values[$key] = $value;
            }
        }
        foreach ($_ENV + getenv() as $key => $value) {
            if (is_string($value) && (str_starts_with($key, 'SHAFTOLI_') || isset($values[$key]))) {
                $values[$key] = $value;
            }
        }
        foreach ($overrides as $key => $value) {
            $values[$key] = (string) $value;
        }
        $values['BASE_DIR'] = $baseDir;
        return new self($values);
    }

    public function get(string $key, string $default = ''): string
    {
        return $this->values[$key] ?? $default;
    }

    public function int(string $key, int $default): int
    {
        $value = $this->values[$key] ?? null;
        return is_numeric($value) ? (int) $value : $default;
    }

    public function bool(string $key, bool $default = false): bool
    {
        $value = $this->values[$key] ?? null;
        if ($value === null || $value === '') {
            return $default;
        }
        return in_array(strtolower($value), ['1', 'true', 'yes', 'on'], true);
    }

    /** Folder for uploaded resumes, logs and cached tokens. Never inside public/. */
    public function storagePath(string $sub = ''): string
    {
        $base = rtrim($this->get('STORAGE_PATH', $this->get('BASE_DIR') . '/storage'), '/');
        return $sub === '' ? $base : $base . '/' . ltrim($sub, '/');
    }

    /** Public address of this backend, used in links inside emails. */
    public function appUrl(): string
    {
        return rtrim($this->get('APP_URL', 'http://localhost:8080'), '/');
    }
}
