<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

use Shaftoli\Controllers\ApplicationController;

final class ApplicationTest extends TestCase
{
    public function testApplyOnceAndRecruiterIsNotified(): void
    {
        [$recruiter, $recruiterId] = $this->signUp('recruiter', 'r@example.test', 'Softromeda');
        [$hunter, $hunterId] = $this->signUp('job_hunter', 'h@example.test', 'Umida');
        $this->call('POST', '/me/devices', ['token' => 'recruiter-phone'], $recruiter);
        $job = $this->postJob($recruiter);

        $this->assertSame(403, $this->apply($recruiter, $job['id'])->status);
        $bad = $this->apply($hunter, $job['id'], ['email' => 'nope', 'applicant_name' => '']);
        $this->assertSame(422, $bad->status);

        $response = $this->apply($hunter, $job['id']);
        $this->assertSame(201, $response->status, $response->body);
        $application = $response->data()['application'];
        $this->assertSame('applied', $application['status']);
        $this->assertSame($hunterId, $application['applicant_id']);
        $this->assertSame($recruiterId, $application['recruiter_id']);
        $this->assertSame('Android Developer', $application['job_title']);

        $again = $this->apply($hunter, $job['id']);
        $this->assertSame(409, $again->status);
        $this->assertSame('already_applied', $again->data()['error']['code']);

        $this->assertTrue($this->call('GET', "/jobs/{$job['id']}", [], $hunter)->data()['job']['applied']);

        $pushes = $this->flushPushes();
        $this->assertCount(1, $pushes);
        $this->assertSame('recruiter-phone', $pushes[0]['token']);
        $this->assertSame('new_application', $pushes[0]['data']['type']);
        $this->assertSame('New applicant: Umida', $pushes[0]['data']['title']);
        $this->assertSame((string) $application['id'], $pushes[0]['data']['application_id']);
    }

    public function testCannotApplyAfterDeadline(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $job = $this->postJob($recruiter);
        $this->app->db->run('UPDATE jobs SET deadline = ? WHERE id = ?', [gmdate('Y-m-d', strtotime('-3 days')), $job['id']]);
        $response = $this->apply($hunter, $job['id']);
        $this->assertSame(409, $response->status);
        $this->assertSame('deadline_passed', $response->data()['error']['code']);
    }

    public function testEachSideSeesOnlyTheirOwnApplications(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$otherRecruiter] = $this->signUp('recruiter', 'o@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        [$otherHunter] = $this->signUp('job_hunter', 'x@example.test');
        $job = $this->postJob($recruiter);
        $otherJob = $this->postJob($otherRecruiter);
        $mine = $this->apply($hunter, $job['id'])->data()['application'];
        $this->apply($otherHunter, $otherJob['id']);

        $list = fn (string $token) => array_column($this->call('GET', '/applications', [], $token)->data()['applications'], 'id');
        $this->assertSame([$mine['id']], $list($hunter));
        $this->assertSame([$mine['id']], $list($recruiter));
        $this->assertNotContains($mine['id'], $list($otherRecruiter));
        $this->assertNotContains($mine['id'], $list($otherHunter));

        $this->assertSame(404, $this->call('GET', "/applications/{$mine['id']}", [], $otherHunter)->status);
        $this->assertSame(404, $this->call('GET', "/applications/{$mine['id']}", [], $otherRecruiter)->status);

        $detail = $this->call('GET', "/applications/{$mine['id']}", [], $recruiter)->data();
        $this->assertSame('Test User', $detail['applicant_profile']['name']);
        $this->assertSame([['status' => 'applied', 'created_at' => $detail['history'][0]['created_at']]], $detail['history']);
        $this->assertSame([$mine['id']], array_column(
            $this->call('GET', '/applications', [], $recruiter, ['job_id' => (string) $job['id']])->data()['applications'],
            'id'
        ));
    }

    public function testStatusStepsMoveForwardAndNotifyTheApplicant(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test', 'Softromeda');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $this->call('POST', '/me/devices', ['token' => 'hunter-phone'], $hunter);
        $job = $this->postJob($recruiter);
        $id = $this->apply($hunter, $job['id'])->data()['application']['id'];
        $this->flushPushes();

        $this->assertSame(403, $this->call('PATCH', "/applications/$id", ['status' => 'offer'], $hunter)->status);
        $this->assertSame(422, $this->call('PATCH', "/applications/$id", ['status' => 'hired'], $recruiter)->status);

        $reviewed = $this->call('PATCH', "/applications/$id", ['status' => 'reviewed'], $recruiter);
        $this->assertSame(200, $reviewed->status, $reviewed->body);
        $this->assertSame('reviewed', $reviewed->data()['application']['status']);

        $pushes = $this->flushPushes();
        $this->assertCount(1, $pushes);
        $this->assertSame('hunter-phone', $pushes[0]['token']);
        $this->assertSame('status_changed', $pushes[0]['data']['type']);
        $this->assertSame('reviewed', $pushes[0]['data']['status']);

        $back = $this->call('PATCH', "/applications/$id", ['status' => 'applied'], $recruiter);
        $this->assertSame(409, $back->status);

        $this->assertSame(200, $this->call('PATCH', "/applications/$id", ['status' => 'offer'], $recruiter)->status, 'Steps can be skipped');
        $final = $this->call('PATCH', "/applications/$id", ['status' => 'rejected'], $recruiter);
        $this->assertSame(409, $final->status);
        $this->assertSame('This application is already decided.', $final->data()['error']['message']);

        $history = $this->call('GET', "/applications/$id", [], $hunter)->data()['history'];
        $this->assertSame(['applied', 'reviewed', 'offer'], array_column($history, 'status'));
    }

    public function testOtherRecruitersCannotChangeStatus(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$other] = $this->signUp('recruiter', 'o@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $job = $this->postJob($recruiter);
        $id = $this->apply($hunter, $job['id'])->data()['application']['id'];
        $this->assertSame(404, $this->call('PATCH', "/applications/$id", ['status' => 'reviewed'], $other)->status);
    }

    public function testTransitionRules(): void
    {
        $this->assertTrue(ApplicationController::canMove('applied', 'reviewed'));
        $this->assertTrue(ApplicationController::canMove('applied', 'interview'));
        $this->assertTrue(ApplicationController::canMove('interview', 'rejected'));
        $this->assertFalse(ApplicationController::canMove('interview', 'reviewed'));
        $this->assertFalse(ApplicationController::canMove('offer', 'rejected'));
        $this->assertFalse(ApplicationController::canMove('rejected', 'offer'));
    }
}
