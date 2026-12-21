<?php

declare(strict_types=1);

namespace Shaftoli\Push;

/** Used when Firebase Cloud Messaging is not set up, and in tests: records pushes instead of sending them. */
final class LogPushSender implements PushSender
{
    /** @var list<array{token: string, data: array<string, string>}> */
    public array $sent = [];

    /** Tokens that should be reported as no longer valid, for tests. */
    public array $invalidTokens = [];

    public function __construct(private ?string $logFile = null)
    {
    }

    public function send(string $deviceToken, array $data): array
    {
        if (in_array($deviceToken, $this->invalidTokens, true)) {
            return [self::INVALID_TOKEN, 'UNREGISTERED'];
        }
        $this->sent[] = ['token' => $deviceToken, 'data' => $data];
        if ($this->logFile !== null) {
            @mkdir(dirname($this->logFile), 0770, true);
            $line = gmdate('c') . ' ' . substr($deviceToken, 0, 12) . '… ' . json_encode($data, JSON_UNESCAPED_UNICODE) . "\n";
            file_put_contents($this->logFile, $line, FILE_APPEND | LOCK_EX);
        }
        return [self::OK, ''];
    }
}
