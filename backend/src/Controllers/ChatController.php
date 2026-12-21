<?php

declare(strict_types=1);

namespace Shaftoli\Controllers;

use Shaftoli\Auth;
use Shaftoli\Http\Request;
use Shaftoli\Http\Response;
use Shaftoli\Presenter;
use Shaftoli\Push\Notifier;
use Shaftoli\Support\Tokens;
use Shaftoli\Support\Validator;

/**
 * Chat between an applicant and a recruiter. Each application has its own conversation, so only
 * the two people on that application can read or write it.
 */
final class ChatController extends Controller
{
    private const PAGE = 200;

    /** Conversations with at least one message, newest first. */
    public function conversations(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $hunter = $user['role'] === Auth::JOB_HUNTER;
        $params = ['me' => (int) $user['id']];
        $rows = $this->db->all(
            'SELECT a.*, j.title AS job_title, j.company, ' . ApplicationController::unreadSql($params) . ' AS unread_count,
                    m.id AS last_id, m.body AS last_body, m.sender_id AS last_sender, m.created_at AS last_at
               FROM applications a
               JOIN jobs j ON j.id = a.job_id
               JOIN messages m ON m.id = (SELECT MAX(id) FROM messages WHERE application_id = a.id)
              WHERE a.' . ($hunter ? 'applicant_id' : 'recruiter_id') . ' = :me
              ORDER BY m.id DESC',
            $params
        );
        $conversations = array_map(fn (array $row) => [
            'application' => Presenter::application($row),
            'other_name' => $hunter ? (string) $row['company'] : (string) $row['applicant_name'],
            'last_message' => [
                'id' => (int) $row['last_id'],
                'body' => mb_substr((string) $row['last_body'], 0, 140),
                'mine' => (int) $row['last_sender'] === (int) $user['id'],
                'created_at' => Tokens::iso($row['last_at']),
            ],
            'unread_count' => (int) $row['unread_count'],
        ], $rows);
        return Response::json(['conversations' => $conversations]);
    }

    /**
     * GET /applications/{id}/messages[?after_id=N]: the latest messages, or only those after N
     * when the app polls for new ones. Reading them marks them as read.
     */
    public function messages(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $application = $this->findApplicationFor($request->intParam('id'), $user);
        $afterId = max(0, (int) $request->query('after_id'));

        if ($afterId > 0) {
            $rows = $this->db->all(
                'SELECT * FROM messages WHERE application_id = ? AND id > ? ORDER BY id LIMIT ' . self::PAGE,
                [$application['id'], $afterId]
            );
        } else {
            $rows = array_reverse($this->db->all(
                'SELECT * FROM messages WHERE application_id = ? ORDER BY id DESC LIMIT ' . self::PAGE,
                [$application['id']]
            ));
        }
        if ($rows !== []) {
            $this->markRead((int) $application['id'], (int) $user['id'], (int) end($rows)['id']);
        }
        return Response::json([
            'messages' => array_map(fn ($row) => Presenter::message($row, (int) $user['id']), $rows),
        ]);
    }

    public function send(Request $request): Response
    {
        $user = $this->app->auth->user($request);
        $application = $this->findApplicationFor($request->intParam('id'), $user);
        $body = $request->string('body');

        $v = new Validator();
        if ($body === '') {
            $v->add('body', 'Please write a message.');
        }
        $v->maxLength('body', $body, Validator::MAX_TEXT_LENGTH);
        $v->check();

        $id = $this->db->insert('messages', [
            'application_id' => (int) $application['id'],
            'sender_id' => (int) $user['id'],
            'body' => $body,
        ]);
        $this->markRead((int) $application['id'], (int) $user['id'], $id);

        $fromRecruiter = (int) $user['id'] === (int) $application['recruiter_id'];
        $recipient = $fromRecruiter ? (int) $application['applicant_id'] : (int) $application['recruiter_id'];
        $senderName = $fromRecruiter ? (string) $application['company'] : (string) $application['applicant_name'];
        $this->app->notifier->notify(
            $recipient,
            Notifier::NEW_MESSAGE,
            $senderName,
            $body,
            ['application_id' => (int) $application['id'], 'job_title' => (string) $application['job_title']]
        );

        $row = $this->db->one('SELECT * FROM messages WHERE id = ?', [$id]);
        return Response::json(['message' => Presenter::message($row, (int) $user['id'])], 201);
    }

    private function markRead(int $applicationId, int $userId, int $messageId): void
    {
        $this->db->run(
            'INSERT INTO message_reads (application_id, user_id, last_read_message_id) VALUES (?, ?, ?)
             ON DUPLICATE KEY UPDATE last_read_message_id = GREATEST(last_read_message_id, VALUES(last_read_message_id))',
            [$applicationId, $userId, $messageId]
        );
    }
}
