<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Support\Validator;

/** Registers the phone's Firebase Cloud Messaging token so the user gets push notifications. */
final class DeviceController extends Controller
{
    public function register(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $token = $request->string('token');
        $platform = $request->string('platform', 'android') ?: 'android';

        $v = new Validator();
        if ($token === '' || strlen($token) > 512 || !preg_match('/^[\x21-\x7E]+$/', $token)) {
            $v->add('token', 'A valid push token is required.');
        }
        $v->oneOf('platform', $platform, ['android', 'ios', 'web']);
        $v->check();

        // A token belongs to one installed app. If someone else signed in on this phone before,
        // the device moves to the new account so they don't get each other's notifications.
        $this->db->run(
            'INSERT INTO devices (user_id, token, platform) VALUES (:user, :token, :platform)
             ON DUPLICATE KEY UPDATE user_id = VALUES(user_id), platform = VALUES(platform), updated_at = UTC_TIMESTAMP()',
            ['user' => (int) $user['id'], 'token' => $token, 'platform' => $platform]
        );
        return Response::noContent();
    }

    public function unregister(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $this->db->run('DELETE FROM devices WHERE token = ? AND user_id = ?', [$request->string('token'), $user['id']]);
        return Response::noContent();
    }
}
