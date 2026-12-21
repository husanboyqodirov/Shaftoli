<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

final class AuthTest extends TestCase
{
    public function testRegisterRequiresEmailConfirmationBeforeSignIn(): void
    {
        $response = $this->call('POST', '/auth/register', [
            'email' => 'Umida@Example.test', 'password' => 'secret123', 'role' => 'job_hunter',
            'name' => 'Umida', 'gender' => 'Female',
        ]);
        $this->assertSame(201, $response->status);
        $this->assertSame('umida@example.test', $response->data()['user']['email']);
        $this->assertTrue($response->data()['verification_required']);

        $login = $this->call('POST', '/auth/login', ['email' => 'umida@example.test', 'password' => 'secret123']);
        $this->assertSame(403, $login->status);
        $this->assertSame('email_not_verified', $login->data()['error']['code']);

        $page = $this->confirmEmail('umida@example.test');
        $this->assertSame(200, $page->status);
        $this->assertStringContainsString('Email confirmed', $page->body);

        $login = $this->call('POST', '/auth/login', ['email' => 'UMIDA@example.test', 'password' => 'secret123']);
        $this->assertSame(200, $login->status);
        $data = $login->data();
        $this->assertNotEmpty($data['token']);
        $this->assertSame('job_hunter', $data['user']['role']);
        $this->assertSame('Umida', $data['profile']['name']);
        $this->assertSame('Female', $data['profile']['gender']);
        $this->assertNull($data['profile']['resume']);
    }

    public function testConfirmationLinkWorksOnce(): void
    {
        $this->call('POST', '/auth/register', [
            'email' => 'a@example.test', 'password' => 'secret123', 'role' => 'recruiter', 'name' => 'Acme',
        ]);
        $link = $this->lastLink('a@example.test', '/verify-email');
        $this->assertSame(200, $this->call('GET', '/verify-email', [], null, ['token' => $link['token']])->status);
        $this->assertSame(400, $this->call('GET', '/verify-email', [], null, ['token' => $link['token']])->status);
        $this->assertSame(400, $this->call('GET', '/verify-email', [], null, ['token' => 'nope'])->status);
    }

    public function testRegisterValidatesEveryField(): void
    {
        $response = $this->call('POST', '/auth/register', [
            'email' => 'not-an-email', 'password' => 'short', 'role' => 'admin', 'name' => '',
        ]);
        $this->assertSame(422, $response->status);
        $fields = $response->data()['error']['fields'];
        $this->assertArrayHasKey('email', $fields);
        $this->assertArrayHasKey('password', $fields);
        $this->assertArrayHasKey('role', $fields);
        $this->assertArrayHasKey('name', $fields);

        $noGender = $this->call('POST', '/auth/register', [
            'email' => 'b@example.test', 'password' => 'secret123', 'role' => 'job_hunter', 'name' => 'B',
        ]);
        $this->assertSame(422, $noGender->status);
        $this->assertArrayHasKey('gender', $noGender->data()['error']['fields']);
    }

    public function testDuplicateEmailIsRefused(): void
    {
        $this->signUp('recruiter', 'dup@example.test');
        $again = $this->call('POST', '/auth/register', [
            'email' => 'DUP@example.test', 'password' => 'secret123', 'role' => 'recruiter', 'name' => 'Other',
        ]);
        $this->assertSame(409, $again->status);
        $this->assertSame('email_in_use', $again->data()['error']['code']);
    }

    public function testWrongPasswordAndUnknownEmailLookTheSame(): void
    {
        $this->signUp('recruiter', 'r@example.test');
        $wrong = $this->call('POST', '/auth/login', ['email' => 'r@example.test', 'password' => 'wrong1234']);
        $unknown = $this->call('POST', '/auth/login', ['email' => 'nobody@example.test', 'password' => 'wrong1234']);
        $this->assertSame(401, $wrong->status);
        $this->assertSame($wrong->body, $unknown->body);
    }

    public function testRepeatedFailedSignInsAreSlowedDown(): void
    {
        $this->signUp('recruiter', 'r@example.test');
        for ($i = 0; $i < 10; $i++) {
            $this->call('POST', '/auth/login', ['email' => 'r@example.test', 'password' => 'wrong1234']);
        }
        $blocked = $this->call('POST', '/auth/login', ['email' => 'r@example.test', 'password' => 'secret123']);
        $this->assertSame(429, $blocked->status);
        $this->assertSame('too_many_attempts', $blocked->data()['error']['code']);
    }

    public function testTokenIsRequiredAndLogoutEndsTheSession(): void
    {
        $this->assertSame(401, $this->call('GET', '/me')->status);
        $this->assertSame(401, $this->call('GET', '/me', [], 'made-up-token')->status);

        [$token] = $this->signUp('recruiter', 'r@example.test', 'Acme');
        $me = $this->call('GET', '/me', [], $token);
        $this->assertSame(200, $me->status);
        $this->assertSame('Acme', $me->data()['profile']['name']);

        $this->assertSame(204, $this->call('POST', '/auth/logout', [], $token)->status);
        $this->assertSame(401, $this->call('GET', '/me', [], $token)->status);
    }

    public function testTokensAreStoredOnlyAsHashes(): void
    {
        [$token] = $this->signUp('recruiter', 'r@example.test');
        $stored = $this->app->db->value('SELECT token_hash FROM auth_tokens');
        $this->assertSame(hash('sha256', $token), $stored);
        $this->assertNull($this->app->db->value('SELECT 1 FROM auth_tokens WHERE token_hash = ?', [$token]));
    }

    public function testPasswordResetByEmailLink(): void
    {
        [$token] = $this->signUp('job_hunter', 'h@example.test');

        $unknown = $this->call('POST', '/auth/password-reset', ['email' => 'nobody@example.test']);
        $known = $this->call('POST', '/auth/password-reset', ['email' => 'h@example.test']);
        $this->assertSame($unknown->body, $known->body, 'The answer must not reveal who has an account.');

        $link = $this->lastLink('h@example.test', '/reset-password');
        $form = $this->call('GET', '/reset-password', [], null, ['token' => $link['token']]);
        $this->assertSame(200, $form->status);
        $this->assertStringContainsString('<form', $form->body);

        $mismatch = $this->call('POST', '/reset-password', [
            'token' => $link['token'], 'password' => 'newpass123', 'password_confirmation' => 'other123',
        ]);
        $this->assertSame(422, $mismatch->status);

        $done = $this->call('POST', '/reset-password', [
            'token' => $link['token'], 'password' => 'newpass123', 'password_confirmation' => 'newpass123',
        ]);
        $this->assertSame(200, $done->status);
        $this->assertSame(401, $this->call('GET', '/me', [], $token)->status, 'Old sessions end after a reset.');
        $this->assertSame(401, $this->call('POST', '/auth/login', ['email' => 'h@example.test', 'password' => 'secret123'])->status);
        $this->assertSame(200, $this->call('POST', '/auth/login', ['email' => 'h@example.test', 'password' => 'newpass123'])->status);
        $this->assertSame(400, $this->call('GET', '/reset-password', [], null, ['token' => $link['token']])->status);
    }

    public function testResendVerificationIsLimited(): void
    {
        $this->call('POST', '/auth/register', [
            'email' => 'v@example.test', 'password' => 'secret123', 'role' => 'recruiter', 'name' => 'V',
        ]);
        for ($i = 0; $i < 5; $i++) {
            $this->assertSame(200, $this->call('POST', '/auth/resend-verification', ['email' => 'v@example.test'])->status);
        }
        $count = count(array_filter($this->mailer->sent, fn ($m) => $m['to'] === 'v@example.test'));
        $this->assertSame(4, $count, 'One at sign-up and three resends an hour.');
    }

    public function testProfileUpdateChangesOnlyGivenFields(): void
    {
        [$token] = $this->signUp('job_hunter', 'h@example.test', 'Umida');
        $response = $this->call('PUT', '/me/profile', ['skills' => 'Kotlin, PHP', 'phone' => '+82 10 1111 2222'], $token);
        $this->assertSame(200, $response->status, $response->body);
        $profile = $response->data()['profile'];
        $this->assertSame('Umida', $profile['name']);
        $this->assertSame('Kotlin, PHP', $profile['skills']);

        $bad = $this->call('PUT', '/me/profile', ['phone' => 'call me', 'gender' => 'Other', 'name' => ''], $token);
        $this->assertSame(422, $bad->status);
        $this->assertSame(['name', 'phone', 'gender'], array_keys($bad->data()['error']['fields']));
    }

    public function testRecruiterProfileFields(): void
    {
        [$token] = $this->signUp('recruiter', 'r@example.test', 'Acme');
        $bad = $this->call('PUT', '/me/profile', ['website' => 'not a site', 'employees' => 'many'], $token);
        $this->assertSame(422, $bad->status);
        $ok = $this->call('PUT', '/me/profile', ['website' => 'acme.uz', 'employees' => '120', 'self_intro' => 'Hi'], $token);
        $this->assertSame('acme.uz', $ok->data()['profile']['website']);
        $this->assertSame('120', $ok->data()['profile']['employees']);
    }

    public function testInvalidJsonAndUnknownRoutes(): void
    {
        $request = new \Shaftoli\Http\Request('POST', '/api/v1/auth/login', [], [], [], [], '1.1.1.1', true);
        $this->assertSame(400, $this->app->handle($request)->status);
        $this->assertSame(404, $this->call('GET', '/nope')->status);
        $this->assertSame(405, $this->call('DELETE', '/auth/login')->status);
        $this->assertSame(200, $this->call('GET', '/health')->status);
    }
}
