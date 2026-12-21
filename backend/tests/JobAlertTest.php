<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

final class JobAlertTest extends TestCase
{
    public function testSavedSearchesCrud(): void
    {
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');

        $this->assertSame(403, $this->call('POST', '/me/saved-searches', ['query' => 'x'], $recruiter)->status);
        $this->assertSame(422, $this->call('POST', '/me/saved-searches', [], $hunter)->status, 'Needs at least one criterion');
        $bad = $this->call('POST', '/me/saved-searches', ['salary_min' => '500', 'salary_max' => '100'], $hunter);
        $this->assertSame(422, $bad->status);

        $created = $this->call('POST', '/me/saved-searches', ['field' => 'IT, Computers, Internet', 'state' => 'Tashkent'], $hunter);
        $this->assertSame(201, $created->status, $created->body);
        $search = $created->data()['saved_search'];
        $this->assertSame('IT, Computers, Internet in Tashkent', $search['name']);
        $this->assertTrue($search['notify']);

        $off = $this->call('PATCH', "/me/saved-searches/{$search['id']}", ['notify' => false], $hunter);
        $this->assertFalse($off->data()['saved_search']['notify']);

        $this->assertCount(1, $this->call('GET', '/me/saved-searches', [], $hunter)->data()['saved_searches']);
        $this->assertSame(204, $this->call('DELETE', "/me/saved-searches/{$search['id']}", [], $hunter)->status);
        $this->assertSame([], $this->call('GET', '/me/saved-searches', [], $hunter)->data()['saved_searches']);
    }

    public function testMatchingNewJobSendsOneAlert(): void
    {
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        [$quiet] = $this->signUp('job_hunter', 'q@example.test');
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        $this->call('POST', '/me/devices', ['token' => 'hunter-phone'], $hunter);
        $this->call('POST', '/me/devices', ['token' => 'quiet-phone'], $quiet);

        $this->call('POST', '/me/saved-searches', ['field' => 'IT, Computers, Internet', 'state' => 'Tashkent', 'name' => 'IT in Tashkent'], $hunter);
        $this->call('POST', '/me/saved-searches', ['query' => 'kotlin', 'salary_min' => '1000'], $hunter);
        $quietSearch = $this->call('POST', '/me/saved-searches', ['query' => 'kotlin'], $quiet)->data()['saved_search'];
        $this->call('PATCH', "/me/saved-searches/{$quietSearch['id']}", ['notify' => false], $quiet);

        $this->postJob($recruiter, ['state' => 'Samarkand', 'skills' => 'Java', 'description' => 'Backend', 'title' => 'Engineer']);
        $this->assertSame([], $this->flushPushes(), 'No search matches this job');

        $job = $this->postJob($recruiter);
        $pushes = $this->flushPushes();
        $this->assertCount(1, $pushes, 'Two searches match, but the person gets one alert');
        $this->assertSame('hunter-phone', $pushes[0]['token']);
        $this->assertSame('job_alert', $pushes[0]['data']['type']);
        $this->assertSame((string) $job['id'], $pushes[0]['data']['job_id']);
        $this->assertSame('New job: Android Developer', $pushes[0]['data']['title']);
        $this->assertSame(2, (int) $this->app->db->value('SELECT COUNT(*) FROM job_alert_deliveries'));
    }
}
