<?php

declare(strict_types=1);

namespace Shaftoli\Mail;

/** For development and tests: writes each email to a log file instead of sending it. */
final class LogMailer implements Mailer
{
    /** @var list<array{to: string, subject: string, text: string}> */
    public array $sent = [];

    public function __construct(private ?string $logFile = null)
    {
    }

    public function send(string $to, string $subject, string $text): bool
    {
        $this->sent[] = ['to' => $to, 'subject' => $subject, 'text' => $text];
        if ($this->logFile !== null) {
            @mkdir(dirname($this->logFile), 0770, true);
            $entry = sprintf("[%s] To: %s\nSubject: %s\n\n%s\n\n", gmdate('c'), $to, $subject, $text);
            file_put_contents($this->logFile, $entry, FILE_APPEND | LOCK_EX);
        }
        return true;
    }
}
