<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

use Shaftoli\Push\FcmSender;
use Shaftoli\Push\PushSender;

final class PushTest extends TestCase
{
    public function testDeviceMovesToTheAccountThatSignedInLast(): void
    {
        [$first, $firstId] = $this->signUp('job_hunter', 'a@example.test');
        [$second, $secondId] = $this->signUp('job_hunter', 'b@example.test');
        $this->assertSame(422, $this->call('POST', '/me/devices', ['token' => ''], $first)->status);

        $this->assertSame(204, $this->call('POST', '/me/devices', ['token' => 'shared-phone'], $first)->status);
        $this->assertSame(204, $this->call('POST', '/me/devices', ['token' => 'shared-phone'], $second)->status);
        $this->assertSame($secondId, (int) $this->app->db->value('SELECT user_id FROM devices WHERE token = ?', ['shared-phone']));
        $this->assertSame(1, (int) $this->app->db->value('SELECT COUNT(*) FROM devices'));
        $this->assertNotSame($firstId, $secondId);

        $this->assertSame(204, $this->call('POST', '/auth/logout', ['fcm_token' => 'shared-phone'], $second)->status);
        $this->assertSame(0, (int) $this->app->db->value('SELECT COUNT(*) FROM devices'), 'Signing out stops the pushes');
    }

    public function testUninstalledAppsAreForgotten(): void
    {
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $this->call('POST', '/me/devices', ['token' => 'old-phone'], $hunter);
        $this->call('POST', '/me/devices', ['token' => 'new-phone'], $hunter);
        $this->push->invalidTokens = ['old-phone'];

        $userId = (int) $this->app->db->value('SELECT id FROM users');
        $this->app->notifier->notify($userId, 'job_alert', 'Title', 'Body', ['job_id' => 1]);
        $sent = $this->flushPushes();

        $this->assertSame(['new-phone'], array_column($sent, 'token'));
        $this->assertSame(['new-phone'], array_column($this->app->db->all('SELECT token FROM devices'), 'token'));
    }

    public function testTemporaryFailuresAreRetriedLater(): void
    {
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $this->call('POST', '/me/devices', ['token' => 'phone'], $hunter);
        $userId = (int) $this->app->db->value('SELECT id FROM users');

        $failing = new class implements PushSender {
            public function send(string $deviceToken, array $data): array
            {
                return [self::RETRY, '503 UNAVAILABLE'];
            }
        };
        $notifier = new \Shaftoli\Push\Notifier($this->app->db, $failing);
        $notifier->notify($userId, 'job_alert', 'T', 'B');
        $this->assertSame(0, $notifier->flush());

        $row = $this->app->db->one('SELECT * FROM push_outbox');
        $this->assertSame(1, (int) $row['attempts']);
        $this->assertSame('503 UNAVAILABLE', $row['last_error']);
        $this->assertNull($row['sent_at']);
        $this->assertGreaterThan(gmdate('Y-m-d H:i:s'), $row['next_attempt_at']);

        $this->app->db->run('UPDATE push_outbox SET next_attempt_at = UTC_TIMESTAMP()');
        $this->assertSame(1, $this->app->notifier->flush(), 'Sent once the service is back');
    }

    public function testFcmSenderSignsInAndSendsDataMessages(): void
    {
        $key = openssl_pkey_new(['private_key_bits' => 2048, 'private_key_type' => OPENSSL_KEYTYPE_RSA]);
        openssl_pkey_export($key, $pem);
        $public = openssl_pkey_get_details($key)['key'];
        $dir = sys_get_temp_dir() . '/fcm-' . bin2hex(random_bytes(4));
        mkdir($dir);
        file_put_contents("$dir/account.json", json_encode([
            'project_id' => 'shaftoli-test',
            'client_email' => 'push@shaftoli-test.iam.gserviceaccount.com',
            'private_key' => $pem,
            'token_uri' => 'https://oauth2.googleapis.com/token',
        ]));

        $calls = [];
        $http = function (string $method, string $url, array $headers, string $body) use (&$calls, $public) {
            $calls[] = compact('method', 'url', 'headers', 'body');
            if (str_contains($url, 'oauth2')) {
                parse_str($body, $form);
                [$h, $c, $s] = explode('.', $form['assertion']);
                $sig = base64_decode(strtr($s, '-_', '+/'));
                $ok = openssl_verify("$h.$c", $sig, $public, OPENSSL_ALGO_SHA256) === 1;
                return $ok ? [200, '{"access_token":"ya29.test","expires_in":3600}'] : [400, '{}'];
            }
            $message = json_decode($body, true)['message'];
            if ($message['token'] === 'gone') {
                return [404, '{"error":{"code":404,"message":"Requested entity was not found.","details":[{"errorCode":"UNREGISTERED"}]}}'];
            }
            if ($message['token'] === 'busy') {
                return [503, '{"error":{"code":503,"message":"The service is currently unavailable."}}'];
            }
            return [200, '{"name":"projects/shaftoli-test/messages/1"}'];
        };

        $sender = new FcmSender("$dir/account.json", "$dir/token.json", $http);
        $this->assertSame([PushSender::OK, ''], $sender->send('phone-token', ['type' => 'new_message', 'application_id' => 7]));
        $this->assertSame(PushSender::INVALID_TOKEN, $sender->send('gone', ['type' => 'x'])[0]);
        $this->assertSame(PushSender::RETRY, $sender->send('busy', ['type' => 'x'])[0]);

        $this->assertCount(4, $calls, 'One sign-in, cached for the next sends');
        $this->assertSame('https://fcm.googleapis.com/v1/projects/shaftoli-test/messages:send', $calls[1]['url']);
        $this->assertContains('Authorization: Bearer ya29.test', $calls[1]['headers']);
        $sent = json_decode($calls[1]['body'], true)['message'];
        $this->assertSame(['type' => 'new_message', 'application_id' => '7'], $sent['data'], 'FCM data values must be strings');
        $this->assertSame('high', $sent['android']['priority']);

        $claims = json_decode(base64_decode(strtr(explode('.', $sender->signedAssertion(1000))[1], '-_', '+/')), true);
        $this->assertSame('https://www.googleapis.com/auth/firebase.messaging', $claims['scope']);
        $this->assertSame(4600, $claims['exp']);

        array_map('unlink', glob("$dir/*"));
        rmdir($dir);
    }
}
