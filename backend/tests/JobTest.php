<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

final class JobTest extends TestCase
{
    public function testOnlyRecruitersPostAndFieldsAreChecked(): void
    {
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');

        $this->assertSame(403, $this->call('POST', '/jobs', ['title' => 'X'], $hunter)->status);

        $bad = $this->call('POST', '/jobs', [
            'title' => '', 'company' => 'Acme', 'salary' => '-5', 'time_from' => '25:00',
            'deadline' => '2020-01-01', 'email' => 'nope', 'field' => 'IT', 'category' => 'Web',
        ], $recruiter);
        $this->assertSame(422, $bad->status);
        $this->assertEqualsCanonicalizing(
            ['title', 'salary', 'time_from', 'deadline', 'email'],
            array_keys($bad->data()['error']['fields'])
        );

        $job = $this->postJob($recruiter, ['salary' => '2,500.50']);
        $this->assertSame(2500.5, $job['salary']);
        $this->assertSame(0, $job['applicant_count']);
        $this->assertMatchesRegularExpression('/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$/', $job['created_at']);
    }

    public function testFeedSearchAndSorting(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $android = $this->postJob($recruiter, ['title' => 'Android Developer', 'salary' => '1500']);
        $nurse = $this->postJob($recruiter, [
            'title' => 'Nurse', 'field' => 'Medicine, Pharmaceuticals, Healthcare', 'category' => 'Nursing',
            'state' => 'Samarkand', 'salary' => '900', 'skills' => 'Care', 'description' => 'Hospital work',
        ]);
        $noSalary = $this->postJob($recruiter, ['title' => 'Intern', 'salary' => '']);

        $all = $this->call('GET', '/jobs', [], $hunter)->data()['jobs'];
        $this->assertSame([$noSalary['id'], $nurse['id'], $android['id']], array_column($all, 'id'), 'Newest first');
        $this->assertFalse($all[0]['favorite']);
        $this->assertFalse($all[0]['applied']);
        $this->assertArrayNotHasKey('applicant_count', $all[0]);

        $bySalary = $this->call('GET', '/jobs', [], $hunter, ['sort' => 'salary', 'order' => 'asc'])->data()['jobs'];
        $this->assertSame([$nurse['id'], $android['id'], $noSalary['id']], array_column($bySalary, 'id'), 'No salary goes last');

        $search = fn (array $q) => array_column($this->call('GET', '/jobs', [], $hunter, $q)->data()['jobs'], 'id');
        $this->assertSame([$android['id']], $search(['q' => 'kotlin ANDROID']));
        $this->assertSame([], $search(['q' => 'kotlin nurse']));
        $this->assertSame([$nurse['id']], $search(['field' => 'Medicine, Pharmaceuticals, Healthcare']));
        $this->assertSame([$nurse['id']], $search(['state' => 'samar']));
        $this->assertSame([$android['id']], $search(['salary_min' => '1000']));
        $this->assertSame([$nurse['id']], $search(['salary_max' => '1000']));
        $this->assertSame([], $search(['q' => '100%']), 'LIKE wildcards are matched literally');
        $this->assertSame(422, $this->call('GET', '/jobs', [], $hunter, ['salary_min' => 'lots'])->status);
    }

    public function testRecruiterSeesOwnPostsWithApplicantCount(): void
    {
        [$mine] = $this->signUp('recruiter', 'r@example.test');
        [$other] = $this->signUp('recruiter', 'o@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $job = $this->postJob($mine);
        $this->postJob($other);
        $this->apply($hunter, $job['id']);

        $own = $this->call('GET', '/jobs', [], $mine, ['mine' => '1'])->data()['jobs'];
        $this->assertCount(1, $own);
        $this->assertSame(1, $own[0]['applicant_count']);

        $seenByOther = $this->call('GET', "/jobs/{$job['id']}", [], $other)->data()['job'];
        $this->assertNull($seenByOther['applicant_count']);
        $this->assertSame(403, $this->call('GET', '/jobs', [], $hunter, ['mine' => '1'])->status);
    }

    public function testShowJob(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $job = $this->postJob($recruiter);
        $shown = $this->call('GET', "/jobs/{$job['id']}", [], $hunter);
        $this->assertSame(200, $shown->status);
        $this->assertSame('Android Developer', $shown->data()['job']['title']);
        $this->assertSame('09:00', $shown->data()['job']['time_from']);
        $this->assertSame(404, $this->call('GET', '/jobs/999999', [], $hunter)->status);
        $this->assertSame(404, $this->call('GET', '/jobs/abc', [], $hunter)->status);
    }

    public function testFavorites(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $first = $this->postJob($recruiter, ['title' => 'First']);
        $second = $this->postJob($recruiter, ['title' => 'Second']);

        $this->assertSame(204, $this->call('PUT', "/me/favorites/{$first['id']}", [], $hunter)->status);
        $this->assertSame(204, $this->call('PUT', "/me/favorites/{$second['id']}", [], $hunter)->status);
        $this->assertSame(204, $this->call('PUT', "/me/favorites/{$first['id']}", [], $hunter)->status, 'Saving twice is fine');
        $this->assertSame(404, $this->call('PUT', '/me/favorites/424242', [], $hunter)->status);
        $this->assertSame(403, $this->call('PUT', "/me/favorites/{$first['id']}", [], $recruiter)->status);

        $saved = $this->call('GET', '/me/favorites', [], $hunter)->data()['jobs'];
        $this->assertSame(['Second', 'First'], array_column($saved, 'title'));
        $this->assertTrue($saved[0]['favorite']);
        $this->assertTrue($this->call('GET', "/jobs/{$first['id']}", [], $hunter)->data()['job']['favorite']);

        $this->assertSame(204, $this->call('DELETE', "/me/favorites/{$first['id']}", [], $hunter)->status);
        $this->assertSame(['Second'], array_column($this->call('GET', '/me/favorites', [], $hunter)->data()['jobs'], 'title'));
    }
}
