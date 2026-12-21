<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Auth;
use Shaftoli\Http\HttpError;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\JobAlerts;
use Shaftoli\JobSearch;
use Shaftoli\Presenter;
use Shaftoli\Support\Validator;

/** Vacancies: the feed, search, one vacancy, and posting a new one. */
final class JobController extends Controller
{
    /**
     * GET /jobs?q=&field=&education=&country=&state=&salary_min=&salary_max=&sort=date|salary&order=desc|asc&mine=1
     */
    public function index(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $search = self::searchFromQuery($request);
        [$where, $params] = $search->conditions();

        if ($request->query('mine') === '1') {
            if ($user['role'] !== Auth::RECRUITER) {
                throw HttpError::forbidden('Only recruiters have posted vacancies.');
            }
            $where[] = 'j.recruiter_id = :me';
            $params['me'] = (int) $user['id'];
        }

        $order = $request->query('order') === 'asc' ? 'ASC' : 'DESC';
        $orderBy = $request->query('sort') === 'salary'
            ? "j.salary IS NULL, j.salary $order, j.id DESC"
            : "j.created_at $order, j.id $order";
        $limit = min(200, max(1, (int) ($request->query('limit') ?: 100)));
        $offset = max(0, (int) $request->query('offset'));

        $sql = 'SELECT j.*' . $this->extraColumns($user, $params) . ' FROM jobs j'
            . ($where === [] ? '' : ' WHERE ' . implode(' AND ', $where))
            . " ORDER BY $orderBy LIMIT $limit OFFSET $offset";
        $jobs = array_map([Presenter::class, 'job'], $this->db->all($sql, $params));
        return Response::json(['jobs' => $jobs]);
    }

    public function show(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $params = ['id' => $request->intParam('id')];
        $row = $this->db->one('SELECT j.*' . $this->extraColumns($user, $params) . ' FROM jobs j WHERE j.id = :id', $params);
        if ($row === null) {
            throw HttpError::notFound('This vacancy was removed.');
        }
        return Response::json(['job' => Presenter::job($row)]);
    }

    public function create(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::RECRUITER);

        $v = new Validator();
        $title = $request->string('title');
        $company = $request->string('company');
        $field = $request->string('field');
        $category = $request->string('category');
        $deadline = $request->string('deadline');
        $timeFrom = $request->string('time_from');
        $timeUntil = $request->string('time_until');
        $email = $request->string('email');
        $v->required('title', $title);
        $v->required('company', $company);
        $v->required('field', $field, 120);
        $v->required('category', $category, Validator::MAX_TEXT_LENGTH);
        $salary = $v->money('salary', $request->string('salary'));
        $v->time('time_from', $timeFrom);
        $v->time('time_until', $timeUntil);
        $v->date('deadline', $deadline);
        if ($deadline !== '' && $deadline < gmdate('Y-m-d', time() - 86400)) {
            $v->add('deadline', 'The deadline has already passed.');
        }
        $v->phone('phone', $request->string('phone'));
        $v->email('email', $email, optional: true);
        foreach (['state', 'country'] as $key) {
            $v->maxLength($key, $request->string($key), 80);
        }
        $v->maxLength('education', $request->string('education'), 120);
        foreach (['address', 'description', 'skills'] as $key) {
            $v->maxLength($key, $request->string($key), Validator::MAX_TEXT_LENGTH);
        }
        $v->check();

        $id = $this->db->insert('jobs', [
            'recruiter_id' => (int) $user['id'],
            'title' => $title,
            'company' => $company,
            'address' => $request->string('address'),
            'state' => $request->string('state'),
            'country' => $request->string('country'),
            'salary' => $salary === null ? null : (string) $salary,
            'education' => $request->string('education'),
            'time_from' => $timeFrom,
            'time_until' => $timeUntil,
            'phone' => $request->string('phone'),
            'email' => $email,
            'description' => $request->string('description'),
            'skills' => $request->string('skills'),
            'field' => $field,
            'category' => $category,
            'deadline' => $deadline === '' ? null : $deadline,
        ]);

        (new JobAlerts($this->db, $this->app->notifier))->dispatch($id);

        $params = ['id' => $id];
        $row = $this->db->one('SELECT j.*' . $this->extraColumns($user, $params) . ' FROM jobs j WHERE j.id = :id', $params);
        return Response::json(['job' => Presenter::job($row)], 201);
    }

    public static function searchFromQuery(Request $request): JobSearch
    {
        $money = function (string $key) use ($request): ?float {
            $value = Validator::parseMoney($request->query($key));
            if ($value === false) {
                throw HttpError::validation([$key => 'Please enter a positive amount.']);
            }
            return $value;
        };
        return new JobSearch(
            mb_substr($request->query('q'), 0, 200),
            $request->query('field'),
            $request->query('education'),
            $request->query('country'),
            $request->query('state'),
            $money('salary_min'),
            $money('salary_max'),
        );
    }

    /** Per-user columns: saved and applied for job seekers, applicant count for recruiters. */
    private function extraColumns(array $user, array &$params): string
    {
        $params['viewer'] = (int) $user['id'];
        if ($user['role'] === Auth::JOB_HUNTER) {
            // Native prepared statements can't use one name twice, so the second use gets its own.
            $params['viewer2'] = (int) $user['id'];
            return ', EXISTS(SELECT 1 FROM favorites f WHERE f.job_id = j.id AND f.user_id = :viewer) AS favorite'
                . ', EXISTS(SELECT 1 FROM applications a WHERE a.job_id = j.id AND a.applicant_id = :viewer2) AS applied';
        }
        // Only the recruiter who posted a vacancy sees how many people applied.
        return ', IF(j.recruiter_id = :viewer, (SELECT COUNT(*) FROM applications a WHERE a.job_id = j.id), NULL) AS applicant_count';
    }
}
