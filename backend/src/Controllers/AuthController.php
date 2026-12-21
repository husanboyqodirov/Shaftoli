<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Auth;
use Shaftoli\Http\HttpError;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Presenter;
use Shaftoli\Support\Tokens;
use Shaftoli\Support\Validator;

/** Sign-up, sign-in, email confirmation and password reset. */
final class AuthController extends Controller
{
    private const VERIFY_HOURS = 48;
    private const RESET_MINUTES = 60;

    public function register(Request $request): Response
    {
        $email = mb_strtolower($request->string('email'));
        $password = (string) ($request->body['password'] ?? '');
        $role = $request->string('role');
        $name = $request->string('name');
        $gender = $request->string('gender');

        $v = new Validator();
        $v->email('email', $email);
        $v->password('password', $password);
        $v->oneOf('role', $role, [Auth::JOB_HUNTER, Auth::RECRUITER]);
        $v->name('name', $name);
        if ($role === Auth::JOB_HUNTER) {
            $v->oneOf('gender', $gender, ['Male', 'Female']);
        }
        $v->check();

        $ipBucket = 'register:' . $request->ip;
        if ($this->app->auth->tooManyAttempts($ipBucket, 20, 60)) {
            throw new HttpError(429, 'too_many_attempts', 'Too many attempts. Please try again later.');
        }
        $this->app->auth->hit($ipBucket);

        if ($this->db->value('SELECT id FROM users WHERE email = ?', [$email]) !== null) {
            throw HttpError::conflict('email_in_use', 'An account with this email already exists.');
        }

        $requireVerification = $this->app->config->bool('REQUIRE_EMAIL_VERIFICATION', true);
        $userId = $this->db->transaction(function () use ($email, $password, $role, $name, $gender, $requireVerification) {
            $userId = $this->db->insert('users', [
                'email' => $email,
                'password_hash' => password_hash($password, PASSWORD_DEFAULT),
                'role' => $role,
                'email_verified_at' => $requireVerification ? null : Tokens::utc(),
            ]);
            if ($role === Auth::JOB_HUNTER) {
                $this->db->insert('job_hunter_profiles', [
                    'user_id' => $userId, 'name' => $name, 'gender' => $gender, 'email' => $email,
                ]);
            } else {
                $this->db->insert('recruiter_profiles', ['user_id' => $userId, 'name' => $name, 'email' => $email]);
            }
            return $userId;
        });

        if ($requireVerification) {
            $this->sendVerification($userId, $email);
        }
        $user = $this->db->one('SELECT * FROM users WHERE id = ?', [$userId]);
        return Response::json([
            'user' => Presenter::user($user),
            'verification_required' => $requireVerification,
        ], 201);
    }

    public function login(Request $request): Response
    {
        $email = mb_strtolower($request->string('email'));
        $password = (string) ($request->body['password'] ?? '');
        if ($email === '' || $password === '') {
            throw HttpError::validation(array_filter([
                'email' => $email === '' ? 'Please enter your email.' : null,
                'password' => $password === '' ? 'Please enter your password.' : null,
            ]));
        }

        $auth = $this->app->auth;
        $emailBucket = 'login:' . $email;
        $ipBucket = 'login-ip:' . $request->ip;
        if ($auth->tooManyAttempts($emailBucket, 10, 15) || $auth->tooManyAttempts($ipBucket, 50, 15)) {
            throw new HttpError(429, 'too_many_attempts', 'Too many attempts. Please wait a few minutes and try again.');
        }

        $user = $this->db->one('SELECT * FROM users WHERE email = ?', [$email]);
        // Hash something even for unknown emails, so the response time doesn't reveal who has an account.
        $hash = $user['password_hash'] ?? password_hash(Tokens::generate(), PASSWORD_DEFAULT);
        if (!password_verify($password, $hash) || $user === null) {
            $auth->hit($emailBucket);
            $auth->hit($ipBucket);
            throw new HttpError(401, 'invalid_credentials', 'The email or password is wrong.');
        }
        if ($user['email_verified_at'] === null) {
            throw new HttpError(403, 'email_not_verified', 'Please confirm your email address first.');
        }
        if (password_needs_rehash($user['password_hash'], PASSWORD_DEFAULT)) {
            $this->db->run('UPDATE users SET password_hash = ? WHERE id = ?', [password_hash($password, PASSWORD_DEFAULT), $user['id']]);
        }
        $auth->clearAttempts($emailBucket);

        $token = $auth->issueToken((int) $user['id']);
        return Response::json(['token' => $token] + ProfileController::payload($this->db, $user));
    }

    public function logout(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $fcmToken = $request->string('fcm_token');
        if ($fcmToken !== '') {
            // Signed-out phones should stop getting this account's notifications.
            $this->db->run('DELETE FROM devices WHERE token = ? AND user_id = ?', [$fcmToken, $user['id']]);
        }
        $this->app->auth->revoke($request);
        return Response::noContent();
    }

    public function resendVerification(Request $request): Response
    {
        $email = mb_strtolower($request->string('email'));
        if ($this->allowEmailRequest('verify:' . $email, $request)) {
            $user = $this->db->one('SELECT id, email_verified_at FROM users WHERE email = ?', [$email]);
            if ($user !== null && $user['email_verified_at'] === null) {
                $this->sendVerification((int) $user['id'], $email);
            }
        }
        // Same answer whether or not the address has an account.
        return Response::json(['message' => 'If this address has an unconfirmed account, we sent a new link.']);
    }

    public function requestPasswordReset(Request $request): Response
    {
        $email = mb_strtolower($request->string('email'));
        if ($this->allowEmailRequest('reset:' . $email, $request)) {
            $user = $this->db->one('SELECT id FROM users WHERE email = ?', [$email]);
            if ($user !== null) {
                $token = $this->createEmailToken((int) $user['id'], 'reset_password', '+' . self::RESET_MINUTES . ' minutes');
                $link = $this->app->config->appUrl() . '/reset-password?token=' . $token;
                $this->app->mailer->send(
                    $email,
                    'Reset your Shaftoli password',
                    "Someone asked to reset the password of your Shaftoli account.\n\n"
                    . "To choose a new password, open this link within an hour:\n$link\n\n"
                    . "If it wasn't you, you can ignore this email. Your password stays the same."
                );
            }
        }
        return Response::json(['message' => 'If this address has an account, we sent a link to reset the password.']);
    }

    public function verifyEmailPage(Request $request): Response
    {
        $row = $this->validEmailToken($request->query('token'), 'verify_email');
        if ($row === null) {
            return $this->page('Link expired', 'This confirmation link is no longer valid. Open the app and sign in to get a new one.', 400);
        }
        $this->db->transaction(function () use ($row) {
            $this->db->run('UPDATE email_tokens SET used_at = UTC_TIMESTAMP() WHERE id = ?', [$row['id']]);
            $this->db->run('UPDATE users SET email_verified_at = COALESCE(email_verified_at, UTC_TIMESTAMP()) WHERE id = ?', [$row['user_id']]);
        });
        return $this->page('Email confirmed', 'Thank you! Your email address is confirmed. You can now sign in to Shaftoli.');
    }

    public function resetPasswordPage(Request $request): Response
    {
        $token = $request->query('token');
        if ($this->validEmailToken($token, 'reset_password') === null) {
            return $this->page('Link expired', 'This link is no longer valid. Ask for a new one from the sign-in screen of the app.', 400);
        }
        return $this->page('Choose a new password', 'Use at least 8 characters with a letter and a number.', 200, $token);
    }

    public function resetPasswordSubmit(Request $request): Response
    {
        $token = $request->string('token');
        $password = (string) ($request->body['password'] ?? '');
        $confirm = (string) ($request->body['password_confirmation'] ?? '');
        $row = $this->validEmailToken($token, 'reset_password');
        if ($row === null) {
            return $this->page('Link expired', 'This link is no longer valid. Ask for a new one from the sign-in screen of the app.', 400);
        }
        $v = new Validator();
        $v->password('password', $password);
        if ($password !== $confirm) {
            $v->add('password', 'The two passwords are different.');
        }
        try {
            $v->check();
        } catch (HttpError $e) {
            return $this->page('Choose a new password', implode(' ', $e->fields), 422, $token);
        }
        $this->db->transaction(function () use ($row, $password) {
            $this->db->run('UPDATE email_tokens SET used_at = UTC_TIMESTAMP() WHERE id = ?', [$row['id']]);
            // Following the emailed link proves the address, so it counts as confirmed too.
            $this->db->run(
                'UPDATE users SET password_hash = ?, email_verified_at = COALESCE(email_verified_at, UTC_TIMESTAMP()) WHERE id = ?',
                [password_hash($password, PASSWORD_DEFAULT), $row['user_id']]
            );
        });
        $this->app->auth->revokeAll((int) $row['user_id']);
        return $this->page('Password changed', 'Your new password is saved. Open the app and sign in with it.');
    }

    private function sendVerification(int $userId, string $email): void
    {
        $token = $this->createEmailToken($userId, 'verify_email', '+' . self::VERIFY_HOURS . ' hours');
        $link = $this->app->config->appUrl() . '/verify-email?token=' . $token;
        $this->app->mailer->send(
            $email,
            'Confirm your Shaftoli account',
            "Welcome to Shaftoli!\n\nPlease confirm your email address by opening this link:\n$link\n\n"
            . "The link works for 48 hours. If you didn't sign up, you can ignore this email."
        );
    }

    private function createEmailToken(int $userId, string $purpose, string $ttl): string
    {
        $token = Tokens::generate();
        $this->db->insert('email_tokens', [
            'user_id' => $userId,
            'purpose' => $purpose,
            'token_hash' => Tokens::hash($token),
            'expires_at' => Tokens::utc($ttl),
        ]);
        return $token;
    }

    private function validEmailToken(string $token, string $purpose): ?array
    {
        if ($token === '') {
            return null;
        }
        return $this->db->one(
            'SELECT * FROM email_tokens WHERE token_hash = ? AND purpose = ? AND used_at IS NULL AND expires_at > UTC_TIMESTAMP()',
            [Tokens::hash($token), $purpose]
        );
    }

    /** At most 3 emails an hour per address, and 20 per network address. */
    private function allowEmailRequest(string $bucket, Request $request): bool
    {
        $auth = $this->app->auth;
        $ipBucket = 'mail-ip:' . $request->ip;
        if ($auth->tooManyAttempts($bucket, 3, 60) || $auth->tooManyAttempts($ipBucket, 20, 60)) {
            return false;
        }
        $auth->hit($bucket);
        $auth->hit($ipBucket);
        return true;
    }

    /** A minimal page for links opened from emails. */
    private function page(string $title, string $message, int $status = 200, ?string $resetToken = null): Response
    {
        $e = fn (string $s) => htmlspecialchars($s, ENT_QUOTES, 'UTF-8');
        $form = '';
        if ($resetToken !== null) {
            $form = '<form method="post" action="/reset-password">'
                . '<input type="hidden" name="token" value="' . $e($resetToken) . '">'
                . '<label>New password<input type="password" name="password" autocomplete="new-password" required minlength="8"></label>'
                . '<label>Repeat it<input type="password" name="password_confirmation" autocomplete="new-password" required minlength="8"></label>'
                . '<button type="submit">Save password</button></form>';
        }
        $html = '<!DOCTYPE html><html lang="en"><head><meta charset="utf-8">'
            . '<meta name="viewport" content="width=device-width, initial-scale=1"><meta name="referrer" content="no-referrer">'
            . '<title>' . $e($title) . ' · Shaftoli</title><style>'
            . 'body{font-family:system-ui,sans-serif;max-width:28rem;margin:3rem auto;padding:0 1rem;color:#222}'
            . 'h1{color:#e0603a;font-size:1.5rem}label{display:block;margin:1rem 0}'
            . 'input{display:block;width:100%;padding:.6rem;margin-top:.3rem;font-size:1rem;box-sizing:border-box}'
            . 'button{background:#e0603a;color:#fff;border:0;padding:.7rem 1.2rem;font-size:1rem;border-radius:.4rem}'
            . '</style></head><body><h1>' . $e($title) . '</h1><p>' . $e($message) . '</p>' . $form . '</body></html>';
        return Response::html($html, $status);
    }
}
