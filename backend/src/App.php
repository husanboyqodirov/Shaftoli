<?php

declare(strict_types=1);

namespace Shaftoli;

use Shaftoli\Controllers\ApplicationController;
use Shaftoli\Controllers\AuthController;
use Shaftoli\Controllers\ChatController;
use Shaftoli\Controllers\DeviceController;
use Shaftoli\Controllers\FavoriteController;
use Shaftoli\Controllers\JobController;
use Shaftoli\Controllers\ProfileController;
use Shaftoli\Controllers\ResumeController;
use Shaftoli\Controllers\SavedSearchController;
use Shaftoli\Http\HttpError;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Http\Router;
use Shaftoli\Mail\LogMailer;
use Shaftoli\Mail\Mailer;
use Shaftoli\Mail\SmtpMailer;
use Shaftoli\Push\FcmSender;
use Shaftoli\Push\LogPushSender;
use Shaftoli\Push\Notifier;
use Shaftoli\Push\PushSender;
use Throwable;

/** Wires the services together and maps every endpoint to its controller. */
final class App
{
    public const API = '/api/v1';

    public readonly Auth $auth;
    public readonly Notifier $notifier;
    private Router $router;

    public function __construct(
        public readonly Config $config,
        public readonly Database $db,
        public readonly Mailer $mailer,
        public readonly PushSender $pushSender,
    ) {
        $this->auth = new Auth($db, $config);
        $this->notifier = new Notifier($db, $pushSender);
        $this->router = new Router();
        $this->routes();
    }

    /** Builds the app from configuration: real SMTP and FCM when they are set up, logs otherwise. */
    public static function fromConfig(Config $config): self
    {
        $mailer = $config->get('MAIL_DRIVER', 'log') === 'smtp'
            ? new SmtpMailer(
                $config->get('MAIL_HOST'),
                $config->int('MAIL_PORT', 587),
                $config->get('MAIL_USERNAME'),
                $config->get('MAIL_PASSWORD'),
                $config->get('MAIL_FROM_ADDRESS'),
                $config->get('MAIL_FROM_NAME', 'Shaftoli'),
                $config->get('MAIL_ENCRYPTION', 'tls'),
            )
            : new LogMailer($config->storagePath('logs/mail.log'));

        $serviceAccount = $config->get('FCM_SERVICE_ACCOUNT_FILE');
        $push = $serviceAccount !== ''
            ? new FcmSender($serviceAccount, $config->storagePath('cache/fcm-token.json'))
            : new LogPushSender($config->storagePath('logs/push.log'));

        return new self($config, Database::connect($config), $mailer, $push);
    }

    public function handle(Request $request): Response
    {
        try {
            if ($request->invalidJson) {
                throw HttpError::badRequest('The request body is not valid JSON.', 'invalid_json');
            }
            return $this->router->dispatch($request);
        } catch (HttpError $e) {
            return $e->toResponse();
        } catch (Throwable $e) {
            error_log('Shaftoli: ' . $e::class . ': ' . $e->getMessage() . ' at ' . $e->getFile() . ':' . $e->getLine());
            if ($this->config->bool('APP_DEBUG')) {
                return Response::error(500, 'server_error', $e->getMessage());
            }
            return Response::error(500, 'server_error', 'Something went wrong. Please try again.');
        }
    }

    private function routes(): void
    {
        $r = $this->router;
        $api = self::API;
        $auth = new AuthController($this);
        $profile = new ProfileController($this);
        $devices = new DeviceController($this);
        $jobs = new JobController($this);
        $favorites = new FavoriteController($this);
        $applications = new ApplicationController($this);
        $chat = new ChatController($this);
        $resume = new ResumeController($this);
        $searches = new SavedSearchController($this);

        $r->add('GET', "$api/health", fn () => Response::json(['status' => 'ok']));

        $r->add('POST', "$api/auth/register", $auth->register(...));
        $r->add('POST', "$api/auth/login", $auth->login(...));
        $r->add('POST', "$api/auth/logout", $auth->logout(...));
        $r->add('POST', "$api/auth/resend-verification", $auth->resendVerification(...));
        $r->add('POST', "$api/auth/password-reset", $auth->requestPasswordReset(...));
        // These two are opened from links in emails, so they answer with web pages.
        $r->add('GET', '/verify-email', $auth->verifyEmailPage(...));
        $r->add('GET', '/reset-password', $auth->resetPasswordPage(...));
        $r->add('POST', '/reset-password', $auth->resetPasswordSubmit(...));

        $r->add('GET', "$api/me", $profile->me(...));
        $r->add('PUT', "$api/me/profile", $profile->update(...));
        $r->add('POST', "$api/me/devices", $devices->register(...));
        $r->add('DELETE', "$api/me/devices", $devices->unregister(...));
        $r->add('POST', "$api/me/resume", $resume->upload(...));
        $r->add('DELETE', "$api/me/resume", $resume->delete(...));
        $r->add('GET', "$api/users/{id}/resume", $resume->download(...));

        $r->add('GET', "$api/jobs", $jobs->index(...));
        $r->add('POST', "$api/jobs", $jobs->create(...));
        $r->add('GET', "$api/jobs/{id}", $jobs->show(...));
        $r->add('POST', "$api/jobs/{id}/applications", $applications->apply(...));

        $r->add('GET', "$api/me/favorites", $favorites->index(...));
        $r->add('PUT', "$api/me/favorites/{id}", $favorites->add(...));
        $r->add('DELETE', "$api/me/favorites/{id}", $favorites->remove(...));

        $r->add('GET', "$api/applications", $applications->index(...));
        $r->add('GET', "$api/applications/{id}", $applications->show(...));
        $r->add('PATCH', "$api/applications/{id}", $applications->updateStatus(...));

        $r->add('GET', "$api/conversations", $chat->conversations(...));
        $r->add('GET', "$api/applications/{id}/messages", $chat->messages(...));
        $r->add('POST', "$api/applications/{id}/messages", $chat->send(...));

        $r->add('GET', "$api/me/saved-searches", $searches->index(...));
        $r->add('POST', "$api/me/saved-searches", $searches->create(...));
        $r->add('PATCH', "$api/me/saved-searches/{id}", $searches->update(...));
        $r->add('DELETE', "$api/me/saved-searches/{id}", $searches->delete(...));
    }
}
