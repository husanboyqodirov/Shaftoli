<?php

declare(strict_types=1);

namespace Shaftoli\Mail;

use RuntimeException;

/**
 * A small SMTP client: STARTTLS (port 587) or TLS from the start (port 465), then AUTH LOGIN.
 * Enough for a transactional mail service such as Mailgun, SendGrid, Amazon SES or Gmail.
 */
final class SmtpMailer implements Mailer
{
    /** @var resource|null */
    private $socket = null;

    public function __construct(
        private string $host,
        private int $port,
        private string $username,
        private string $password,
        private string $fromAddress,
        private string $fromName = 'Shaftoli',
        private string $encryption = 'tls',
        private int $timeout = 15,
    ) {
    }

    public function send(string $to, string $subject, string $text): bool
    {
        try {
            $this->connect();
            $this->command('MAIL FROM:<' . $this->fromAddress . '>', 250);
            $this->command('RCPT TO:<' . $to . '>', [250, 251]);
            $this->command('DATA', 354);
            $this->write($this->buildMessage($to, $subject, $text) . "\r\n.");
            $this->expect(250);
            $this->command('QUIT', 221);
            return true;
        } catch (RuntimeException $e) {
            error_log('Shaftoli mail to ' . $to . ' failed: ' . $e->getMessage());
            return false;
        } finally {
            if (is_resource($this->socket)) {
                fclose($this->socket);
            }
            $this->socket = null;
        }
    }

    private function connect(): void
    {
        $scheme = $this->encryption === 'ssl' ? 'ssl://' : 'tcp://';
        $socket = @stream_socket_client($scheme . $this->host . ':' . $this->port, $errno, $error, $this->timeout);
        if ($socket === false) {
            throw new RuntimeException("Cannot connect: $error ($errno)");
        }
        stream_set_timeout($socket, $this->timeout);
        $this->socket = $socket;
        $this->expect(220);
        $this->command('EHLO ' . (gethostname() ?: 'localhost'), 250);
        if ($this->encryption === 'tls') {
            $this->command('STARTTLS', 220);
            if (!stream_socket_enable_crypto($socket, true, STREAM_CRYPTO_METHOD_TLSv1_2_CLIENT | STREAM_CRYPTO_METHOD_TLSv1_3_CLIENT)) {
                throw new RuntimeException('STARTTLS failed');
            }
            $this->command('EHLO ' . (gethostname() ?: 'localhost'), 250);
        }
        if ($this->username !== '') {
            $this->command('AUTH LOGIN', 334);
            $this->command(base64_encode($this->username), 334);
            $this->command(base64_encode($this->password), 235);
        }
    }

    private function buildMessage(string $to, string $subject, string $text): string
    {
        $headers = [
            'Date: ' . gmdate('D, d M Y H:i:s') . ' +0000',
            'From: ' . mb_encode_mimeheader($this->fromName) . ' <' . $this->fromAddress . '>',
            'To: <' . $to . '>',
            'Subject: ' . mb_encode_mimeheader($subject),
            'Message-ID: <' . bin2hex(random_bytes(12)) . '@' . (explode('@', $this->fromAddress)[1] ?? 'localhost') . '>',
            'MIME-Version: 1.0',
            'Content-Type: text/plain; charset=UTF-8',
            'Content-Transfer-Encoding: base64',
        ];
        $body = rtrim(chunk_split(base64_encode($text), 76, "\r\n"));
        return implode("\r\n", $headers) . "\r\n\r\n" . $body;
    }

    /** @param int|list<int> $expected */
    private function command(string $line, int|array $expected): void
    {
        $this->write($line);
        $this->expect($expected);
    }

    private function write(string $line): void
    {
        if (fwrite($this->socket, $line . "\r\n") === false) {
            throw new RuntimeException('Write failed');
        }
    }

    /** @param int|list<int> $expected */
    private function expect(int|array $expected): void
    {
        $response = '';
        while (($line = fgets($this->socket, 1024)) !== false) {
            $response .= $line;
            if (strlen($line) < 4 || $line[3] === ' ') {
                break;
            }
        }
        $code = (int) substr($response, 0, 3);
        if (!in_array($code, (array) $expected, true)) {
            throw new RuntimeException('Unexpected reply: ' . trim($response));
        }
    }
}
