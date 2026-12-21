<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

use PHPUnit\Framework\TestCase as BaseTestCase;
use Shaftoli\App;
use Shaftoli\Config;
use Shaftoli\Database;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Mail\LogMailer;
use Shaftoli\Migrator;
use Shaftoli\Push\LogPushSender;

/**
 * Runs requests through the whole app against a real MySQL database.
 * The database named by TEST_DB_NAME (default shaftoli_test) is emptied before every test.
 */
abstract class TestCase extends BaseTestCase
{
    private static ?Database $db = null;

    protected App $app;
    protected LogMailer $mailer;
    protected LogPushSender $push;
    protected string $storage;

    public static function database(): Database
    {
        if (self::$db === null) {
            $config = self::testConfig();
            self::$db = Database::connect($config);
            $migrator = new Migrator(self::$db, dirname(__DIR__) . '/database/migrations');
            $migrator->reset();
            $migrator->migrate();
        }
        return self::$db;
    }

    protected static function testConfig(array $overrides = []): Config
    {
        $env = fn (string $key, string $default) => getenv($key) !== false ? (string) getenv($key) : $default;
        return Config::load('/nonexistent', $overrides + [
            'APP_ENV' => 'testing',
            'APP_URL' => 'https://api.test',
            'DB_HOST' => $env('TEST_DB_HOST', '127.0.0.1'),
            'DB_PORT' => $env('TEST_DB_PORT', '3306'),
            'DB_NAME' => $env('TEST_DB_NAME', 'shaftoli_test'),
            'DB_USER' => $env('TEST_DB_USER', 'shaftoli'),
            'DB_PASSWORD' => $env('TEST_DB_PASSWORD', 'shaftoli'),
            'STORAGE_PATH' => sys_get_temp_dir() . '/shaftoli-test-' . getmypid(),
            'RESUME_MAX_BYTES' => '100000',
        ]);
    }

    protected function setUp(): void
    {
        $db = self::database();
        $db->pdo()->exec('SET FOREIGN_KEY_CHECKS = 0');
        foreach ($db->all('SHOW TABLES') as $row) {
            $table = (string) array_values($row)[0];
            if ($table !== 'schema_migrations') {
                $db->pdo()->exec("TRUNCATE TABLE `$table`");
            }
        }
        $db->pdo()->exec('SET FOREIGN_KEY_CHECKS = 1');

        $config = self::testConfig();
        $this->storage = $config->storagePath();
        $this->mailer = new LogMailer();
        $this->push = new LogPushSender();
        $this->app = new App($config, $db, $this->mailer, $this->push);
    }

    protected function tearDown(): void
    {
        if (is_dir($this->storage)) {
            $it = new \RecursiveIteratorIterator(
                new \RecursiveDirectoryIterator($this->storage, \FilesystemIterator::SKIP_DOTS),
                \RecursiveIteratorIterator::CHILD_FIRST
            );
            foreach ($it as $file) {
                $file->isDir() ? rmdir($file->getPathname()) : unlink($file->getPathname());
            }
            rmdir($this->storage);
        }
    }

    protected function call(
        string $method,
        string $path,
        array $body = [],
        ?string $token = null,
        array $query = [],
        array $files = [],
        string $ip = '10.0.0.1',
    ): Response {
        $headers = $token === null ? [] : ['authorization' => 'Bearer ' . $token];
        // The email-link pages live outside the API prefix.
        $pages = ['/verify-email', '/reset-password'];
        $fullPath = str_starts_with($path, '/api/') || in_array($path, $pages, true) ? $path : App::API . $path;
        return $this->app->handle(new Request($method, $fullPath, $query, $body, $headers, $files, $ip));
    }

    /** Registers, confirms the email and signs in. Returns [token, user id]. */
    protected function signUp(string $role, string $email, string $name = 'Test User'): array
    {
        $response = $this->call('POST', '/auth/register', [
            'email' => $email,
            'password' => 'secret123',
            'role' => $role,
            'name' => $name,
            'gender' => 'Female',
        ]);
        $this->assertSame(201, $response->status, $response->body);
        $this->confirmEmail($email);

        $login = $this->call('POST', '/auth/login', ['email' => $email, 'password' => 'secret123']);
        $this->assertSame(200, $login->status, $login->body);
        return [$login->data()['token'], $login->data()['user']['id']];
    }

    /** Opens the link from the last confirmation email sent to $email. */
    protected function confirmEmail(string $email): Response
    {
        $link = $this->lastLink($email, '/verify-email');
        return $this->call('GET', '/verify-email', [], null, ['token' => $link['token']]);
    }

    /** @return array{token: string} */
    protected function lastLink(string $email, string $path): array
    {
        foreach (array_reverse($this->mailer->sent) as $mail) {
            if ($mail['to'] === $email && preg_match('#https://api\.test' . preg_quote($path, '#') . '\?token=([A-Za-z0-9_-]+)#', $mail['text'], $m)) {
                return ['token' => $m[1]];
            }
        }
        $this->fail("No email with $path was sent to $email");
    }

    protected function postJob(string $token, array $overrides = []): array
    {
        $response = $this->call('POST', '/jobs', $overrides + [
            'title' => 'Android Developer',
            'company' => 'Softromeda',
            'address' => 'Amir Temur 1',
            'state' => 'Tashkent',
            'country' => 'Uzbekistan',
            'salary' => '1500',
            'education' => 'Bachelor',
            'time_from' => '09:00',
            'time_until' => '18:00',
            'phone' => '+998 90 123 45 67',
            'email' => 'jobs@softromeda.test',
            'description' => 'Build Kotlin apps',
            'skills' => 'Kotlin, REST',
            'field' => 'IT, Computers, Internet',
            'category' => 'Mobile development',
            'deadline' => gmdate('Y-m-d', strtotime('+30 days')),
        ], $token);
        $this->assertSame(201, $response->status, $response->body);
        return $response->data()['job'];
    }

    protected function apply(string $token, int $jobId, array $overrides = []): \Shaftoli\Http\Response
    {
        return $this->call('POST', "/jobs/$jobId/applications", $overrides + [
            'applicant_name' => 'Umida',
            'gender' => 'Female',
            'education' => 'Bachelor',
            'skills' => 'Kotlin',
            'email' => 'umida@example.test',
            'phone' => '+82 10 1234 5678',
            'experience' => '3 years',
        ], $token);
    }

    /** Sends the queued pushes through the fake sender and returns what it got. */
    protected function flushPushes(): array
    {
        $this->push->sent = [];
        $this->app->notifier->flush();
        return $this->push->sent;
    }
}
