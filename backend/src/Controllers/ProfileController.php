<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Auth;
use Shaftoli\Database;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Presenter;
use Shaftoli\Support\Validator;

/** The signed-in user's own account and profile. */
final class ProfileController extends Controller
{
    private const HUNTER_TEXT = ['address', 'education', 'skills', 'self_intro', 'work_history'];
    private const RECRUITER_TEXT = ['address', 'self_intro'];

    /** {user, profile} for a user row. */
    public static function payload(Database $db, array $user): array
    {
        $table = $user['role'] === Auth::JOB_HUNTER ? 'job_hunter_profiles' : 'recruiter_profiles';
        $profile = $db->one("SELECT * FROM $table WHERE user_id = ?", [$user['id']]) ?? [];
        return [
            'user' => Presenter::user($user),
            'profile' => $user['role'] === Auth::JOB_HUNTER
                ? Presenter::hunterProfile($profile)
                : Presenter::recruiterProfile($profile),
        ];
    }

    public function me(Request $request): Response
    {
        return Response::json(self::payload($this->db, $this->app->auth->user($request)));
    }

    /** Changes the fields that are present in the body and leaves the others as they are. */
    public function update(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $hunter = $user['role'] === Auth::JOB_HUNTER;

        $v = new Validator();
        $changes = [];
        $take = function (string $key) use ($request, &$changes): ?string {
            if (!$request->has($key)) {
                return null;
            }
            return $changes[$key] = $request->string($key);
        };

        if (($name = $take('name')) !== null) {
            $v->name('name', $name);
        }
        if (($email = $take('email')) !== null) {
            $v->email('email', $email, optional: true);
        }
        if (($phone = $take('phone')) !== null) {
            $v->phone('phone', $phone);
        }
        if (($field = $take('field')) !== null) {
            $v->maxLength('field', $field, 120);
        }
        foreach ($hunter ? self::HUNTER_TEXT : self::RECRUITER_TEXT as $key) {
            if (($text = $take($key)) !== null) {
                $v->maxLength($key, $text, Validator::MAX_TEXT_LENGTH);
            }
        }
        if ($hunter) {
            if (($gender = $take('gender')) !== null) {
                $v->oneOf('gender', $gender, ['Male', 'Female']);
            }
        } else {
            if (($website = $take('website')) !== null) {
                $v->website('website', $website);
            }
            if (($employees = $take('employees')) !== null && $employees !== '' && !preg_match('/^\d{1,9}$/', $employees)) {
                $v->add('employees', 'Please enter a whole number.');
            }
        }
        $v->check();

        if ($changes !== []) {
            $table = $hunter ? 'job_hunter_profiles' : 'recruiter_profiles';
            $set = implode(', ', array_map(fn ($c) => "`$c` = :$c", array_keys($changes)));
            $this->db->run("UPDATE $table SET $set WHERE user_id = :user_id", $changes + ['user_id' => (int) $user['id']]);
        }
        return Response::json(self::payload($this->db, $user));
    }
}
