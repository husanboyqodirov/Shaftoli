<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Auth;
use Shaftoli\Http\HttpError;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\JobSearch;
use Shaftoli\Presenter;
use Shaftoli\Support\Validator;

/** Saved searches. With alerts on, each new matching vacancy sends a push notification. */
final class SavedSearchController extends Controller
{
    private const MAX_PER_USER = 20;

    public function index(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $rows = $this->db->all('SELECT * FROM saved_searches WHERE user_id = ? ORDER BY id DESC', [$user['id']]);
        return Response::json(['saved_searches' => array_map([Presenter::class, 'savedSearch'], $rows)]);
    }

    public function create(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);

        $v = new Validator();
        $values = [];
        foreach (['query' => 200, 'field' => 120, 'education' => 120, 'country' => 80, 'state' => 80] as $key => $max) {
            $values[$key] = $request->string($key);
            $v->maxLength($key, $values[$key], $max);
        }
        $min = $v->money('salary_min', $request->string('salary_min'));
        $max = $v->money('salary_max', $request->string('salary_max'));
        if ($min !== null && $max !== null && $min > $max) {
            $v->add('salary_max', 'The highest salary is below the lowest.');
        }
        $name = $request->string('name');
        $v->maxLength('name', $name, Validator::MAX_NAME_LENGTH);
        $v->check();

        $search = new JobSearch($values['query'], $values['field'], $values['education'], $values['country'], $values['state'], $min, $max);
        if ($search->isEmpty()) {
            throw HttpError::validation(['query' => 'Choose at least one thing to search for.']);
        }
        $count = (int) $this->db->value('SELECT COUNT(*) FROM saved_searches WHERE user_id = ?', [$user['id']]);
        if ($count >= self::MAX_PER_USER) {
            throw HttpError::conflict('too_many_saved_searches', 'You can keep up to ' . self::MAX_PER_USER . ' saved searches. Remove one first.');
        }

        $id = $this->db->insert('saved_searches', $values + [
            'user_id' => (int) $user['id'],
            'name' => $name !== '' ? $name : self::defaultName($values),
            'salary_min' => $min === null ? null : (string) $min,
            'salary_max' => $max === null ? null : (string) $max,
            'notify' => $request->has('notify') ? (int) (bool) $request->body['notify'] : 1,
        ]);
        $row = $this->db->one('SELECT * FROM saved_searches WHERE id = ?', [$id]);
        return Response::json(['saved_search' => Presenter::savedSearch($row)], 201);
    }

    /** PATCH {"notify": false} turns alerts off; {"name": "..."} renames. */
    public function update(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $row = $this->find($request->intParam('id'), (int) $user['id']);
        $changes = [];
        if ($request->has('notify')) {
            $changes['notify'] = (int) filter_var($request->body['notify'], FILTER_VALIDATE_BOOLEAN);
        }
        if ($request->has('name')) {
            $v = new Validator();
            $v->required('name', $request->string('name'));
            $v->check();
            $changes['name'] = $request->string('name');
        }
        if ($changes !== []) {
            $set = implode(', ', array_map(fn ($c) => "`$c` = :$c", array_keys($changes)));
            $this->db->run("UPDATE saved_searches SET $set WHERE id = :id", $changes + ['id' => (int) $row['id']]);
        }
        return Response::json(['saved_search' => Presenter::savedSearch($this->find((int) $row['id'], (int) $user['id']))]);
    }

    public function delete(Request $request): Response
    {
        $user = $this->app->auth->requireRole($request, Auth::JOB_HUNTER);
        $this->db->run('DELETE FROM saved_searches WHERE id = ? AND user_id = ?', [$request->intParam('id'), $user['id']]);
        return Response::noContent();
    }

    private function find(int $id, int $userId): array
    {
        $row = $this->db->one('SELECT * FROM saved_searches WHERE id = ? AND user_id = ?', [$id, $userId]);
        if ($row === null) {
            throw HttpError::notFound('Saved search not found.');
        }
        return $row;
    }

    /** "IT, Computers, Internet in Tashkent", built from what was searched. */
    private static function defaultName(array $values): string
    {
        $what = $values['query'] !== '' ? $values['query'] : ($values['field'] !== '' ? $values['field'] : 'Jobs');
        $where = $values['state'] !== '' ? $values['state'] : $values['country'];
        $name = $where !== '' ? "$what in $where" : $what;
        return mb_substr($name, 0, Validator::MAX_NAME_LENGTH);
    }
}
