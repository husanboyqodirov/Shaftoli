<?php

declare(strict_types=1);

namespace Shaftoli;

use Shaftoli\Support\Tokens;

/** Turns database rows into the JSON shapes the app reads. Field names are snake_case. */
final class Presenter
{
    public static function user(array $row): array
    {
        return [
            'id' => (int) $row['id'],
            'email' => (string) $row['email'],
            'role' => (string) $row['role'],
            'email_verified' => $row['email_verified_at'] !== null,
        ];
    }

    public static function hunterProfile(array $row): array
    {
        return [
            'user_id' => (int) $row['user_id'],
            'name' => (string) $row['name'],
            'gender' => (string) $row['gender'],
            'address' => (string) ($row['address'] ?? ''),
            'education' => (string) ($row['education'] ?? ''),
            'email' => (string) $row['email'],
            'phone' => (string) $row['phone'],
            'skills' => (string) ($row['skills'] ?? ''),
            'field' => (string) $row['field'],
            'self_intro' => (string) ($row['self_intro'] ?? ''),
            'work_history' => (string) ($row['work_history'] ?? ''),
            'resume' => self::resume($row),
        ];
    }

    public static function resume(array $row): ?array
    {
        if (empty($row['resume_path'])) {
            return null;
        }
        return [
            'file_name' => (string) $row['resume_name'],
            'size' => (int) $row['resume_size'],
            'uploaded_at' => Tokens::iso($row['resume_uploaded_at']),
        ];
    }

    public static function recruiterProfile(array $row): array
    {
        return [
            'user_id' => (int) $row['user_id'],
            'name' => (string) $row['name'],
            'address' => (string) ($row['address'] ?? ''),
            'email' => (string) $row['email'],
            'phone' => (string) $row['phone'],
            'field' => (string) $row['field'],
            'self_intro' => (string) ($row['self_intro'] ?? ''),
            'website' => (string) $row['website'],
            'employees' => (string) $row['employees'],
        ];
    }

    public static function job(array $row): array
    {
        $job = [
            'id' => (int) $row['id'],
            'recruiter_id' => (int) $row['recruiter_id'],
            'title' => (string) $row['title'],
            'company' => (string) $row['company'],
            'address' => (string) ($row['address'] ?? ''),
            'state' => (string) $row['state'],
            'country' => (string) $row['country'],
            'salary' => $row['salary'] === null ? null : (float) $row['salary'],
            'education' => (string) $row['education'],
            'time_from' => (string) $row['time_from'],
            'time_until' => (string) $row['time_until'],
            'phone' => (string) $row['phone'],
            'email' => (string) $row['email'],
            'description' => (string) ($row['description'] ?? ''),
            'skills' => (string) ($row['skills'] ?? ''),
            'field' => (string) $row['field'],
            'category' => (string) ($row['category'] ?? ''),
            'deadline' => $row['deadline'] === null ? null : (string) $row['deadline'],
            'created_at' => Tokens::iso($row['created_at']),
        ];
        foreach (['favorite', 'applied'] as $flag) {
            if (array_key_exists($flag, $row)) {
                $job[$flag] = (bool) $row[$flag];
            }
        }
        if (array_key_exists('applicant_count', $row)) {
            $job['applicant_count'] = $row['applicant_count'] === null ? null : (int) $row['applicant_count'];
        }
        return $job;
    }

    public static function application(array $row): array
    {
        $application = [
            'id' => (int) $row['id'],
            'job_id' => (int) $row['job_id'],
            'job_title' => (string) $row['job_title'],
            'company' => (string) $row['company'],
            'applicant_id' => (int) $row['applicant_id'],
            'recruiter_id' => (int) $row['recruiter_id'],
            'applicant_name' => (string) $row['applicant_name'],
            'gender' => (string) $row['gender'],
            'education' => (string) ($row['education'] ?? ''),
            'skills' => (string) ($row['skills'] ?? ''),
            'email' => (string) $row['email'],
            'phone' => (string) $row['phone'],
            'experience' => (string) $row['experience'],
            'status' => (string) $row['status'],
            'created_at' => Tokens::iso($row['created_at']),
            'updated_at' => Tokens::iso($row['updated_at']),
        ];
        if (array_key_exists('unread_count', $row)) {
            $application['unread_count'] = (int) $row['unread_count'];
        }
        return $application;
    }

    public static function message(array $row, int $viewerId): array
    {
        return [
            'id' => (int) $row['id'],
            'application_id' => (int) $row['application_id'],
            'sender_id' => (int) $row['sender_id'],
            'mine' => (int) $row['sender_id'] === $viewerId,
            'body' => (string) $row['body'],
            'created_at' => Tokens::iso($row['created_at']),
        ];
    }

    public static function savedSearch(array $row): array
    {
        return [
            'id' => (int) $row['id'],
            'name' => (string) $row['name'],
            'query' => (string) $row['query'],
            'field' => (string) $row['field'],
            'education' => (string) $row['education'],
            'country' => (string) $row['country'],
            'state' => (string) $row['state'],
            'salary_min' => $row['salary_min'] === null ? null : (float) $row['salary_min'],
            'salary_max' => $row['salary_max'] === null ? null : (float) $row['salary_max'],
            'notify' => (bool) $row['notify'],
            'created_at' => Tokens::iso($row['created_at']),
        ];
    }
}
