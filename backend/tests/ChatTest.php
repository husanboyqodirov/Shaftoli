<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

final class ChatTest extends TestCase
{
    public function testApplicantAndRecruiterChat(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test', 'Softromeda');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        $this->call('POST', '/me/devices', ['token' => 'hunter-phone'], $hunter);
        $this->call('POST', '/me/devices', ['token' => 'recruiter-phone'], $recruiter);
        $job = $this->postJob($recruiter);
        $id = $this->apply($hunter, $job['id'], ['applicant_name' => 'Umida'])->data()['application']['id'];
        $this->flushPushes();

        $this->assertSame([], $this->call('GET', '/conversations', [], $hunter)->data()['conversations']);
        $this->assertSame(422, $this->call('POST', "/applications/$id/messages", ['body' => '   '], $hunter)->status);

        $first = $this->call('POST', "/applications/$id/messages", ['body' => 'Hello, is the job still open?'], $hunter);
        $this->assertSame(201, $first->status, $first->body);
        $this->assertTrue($first->data()['message']['mine']);

        $pushes = $this->flushPushes();
        $this->assertSame('recruiter-phone', $pushes[0]['token']);
        $this->assertSame('new_message', $pushes[0]['data']['type']);
        $this->assertSame('Umida', $pushes[0]['data']['title']);
        $this->assertSame('Hello, is the job still open?', $pushes[0]['data']['body']);

        $conversations = $this->call('GET', '/conversations', [], $recruiter)->data()['conversations'];
        $this->assertCount(1, $conversations);
        $this->assertSame('Umida', $conversations[0]['other_name']);
        $this->assertSame(1, $conversations[0]['unread_count']);
        $this->assertFalse($conversations[0]['last_message']['mine']);

        $read = $this->call('GET', "/applications/$id/messages", [], $recruiter)->data()['messages'];
        $this->assertCount(1, $read);
        $this->assertFalse($read[0]['mine']);
        $this->assertSame(0, $this->call('GET', '/conversations', [], $recruiter)->data()['conversations'][0]['unread_count']);

        $reply = $this->call('POST', "/applications/$id/messages", ['body' => 'Yes! Come on Monday.'], $recruiter);
        $this->assertSame('Softromeda', $this->flushPushes()[0]['data']['title']);
        $this->assertSame(1, $this->call('GET', '/applications', [], $hunter)->data()['applications'][0]['unread_count']);

        $newer = $this->call('GET', "/applications/$id/messages", [], $hunter, ['after_id' => (string) $first->data()['message']['id']]);
        $this->assertSame([$reply->data()['message']['id']], array_column($newer->data()['messages'], 'id'));
        $this->assertSame(0, $this->call('GET', '/applications', [], $hunter)->data()['applications'][0]['unread_count']);
    }

    public function testOutsidersCannotReadOrWrite(): void
    {
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        [$stranger] = $this->signUp('job_hunter', 's@example.test');
        [$otherRecruiter] = $this->signUp('recruiter', 'o@example.test');
        $job = $this->postJob($recruiter);
        $id = $this->apply($hunter, $job['id'])->data()['application']['id'];
        $this->call('POST', "/applications/$id/messages", ['body' => 'Private'], $hunter);

        foreach ([$stranger, $otherRecruiter] as $token) {
            $this->assertSame(404, $this->call('GET', "/applications/$id/messages", [], $token)->status);
            $this->assertSame(404, $this->call('POST', "/applications/$id/messages", ['body' => 'Hi'], $token)->status);
            $this->assertSame([], $this->call('GET', '/conversations', [], $token)->data()['conversations']);
        }
    }
}
