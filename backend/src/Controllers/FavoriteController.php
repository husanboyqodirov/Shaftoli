<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Auth;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Presenter;

/** A job seeker's saved vacancies. */
final class FavoriteController extends Controller
{
    public function index(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $rows = $this->db->all(
            'SELECT j.*, 1 AS favorite,
                    EXISTS(SELECT 1 FROM applications a WHERE a.job_id = j.id AND a.applicant_id = :me2) AS applied
               FROM favorites f JOIN jobs j ON j.id = f.job_id
              WHERE f.user_id = :me ORDER BY f.created_at DESC, j.id DESC',
            ['me' => (int) $user['id'], 'me2' => (int) $user['id']]
        );
        return Response::json(['jobs' => array_map([Presenter::class, 'job'], $rows)]);
    }

    /** Saving twice is harmless. */
    public function add(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $job = $this->findJob($request->intParam('id'));
        $this->db->run('INSERT IGNORE INTO favorites (user_id, job_id) VALUES (?, ?)', [$user['id'], $job['id']]);
        return Response::noContent();
    }

    public function remove(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $this->db->run('DELETE FROM favorites WHERE user_id = ? AND job_id = ?', [$user['id'], $request->intParam('id')]);
        return Response::noContent();
    }
}
