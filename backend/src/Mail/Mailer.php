<?php

declare(strict_types=1);

namespace Shaftoli\Mail;

interface Mailer
{
    /** Sends a plain-text email. Returns false when it could not be handed to the mail server. */
    public function send(string $to, string $subject, string $text): bool;
}
