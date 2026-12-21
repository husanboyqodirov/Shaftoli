<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

use Shaftoli\Controllers\ResumeController;

final class ResumeTest extends TestCase
{
    private function file(string $content, string $name = 'My CV.pdf'): array
    {
        $path = tempnam(sys_get_temp_dir(), 'cv');
        file_put_contents($path, $content);
        return ['resume' => ['name' => $name, 'type' => 'application/pdf', 'tmp_name' => $path, 'error' => UPLOAD_ERR_OK, 'size' => strlen($content)]];
    }

    private function pdf(): string
    {
        return "%PDF-1.4\n1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n2 0 obj << /Type /Pages /Kids [] /Count 0 >> endobj\n"
            . "trailer << /Root 1 0 R >>\n%%EOF\n";
    }

    public function testUploadReplaceAndDelete(): void
    {
        [$hunter, $hunterId] = $this->signUp('job_hunter', 'h@example.test');

        $response = $this->call('POST', '/me/resume', [], $hunter, [], $this->file($this->pdf()));
        $this->assertSame(201, $response->status, $response->body);
        $this->assertSame('My CV.pdf', $response->data()['resume']['file_name']);
        $firstPath = $this->app->db->value('SELECT resume_path FROM job_hunter_profiles WHERE user_id = ?', [$hunterId]);
        $this->assertFileExists($this->storage . '/' . $firstPath);

        $this->assertSame('My CV.pdf', $this->call('GET', '/me', [], $hunter)->data()['profile']['resume']['file_name']);

        $this->call('POST', '/me/resume', [], $hunter, [], $this->file($this->pdf(), 'new.pdf'));
        $this->assertFileDoesNotExist($this->storage . '/' . $firstPath, 'The old file is removed');

        $own = $this->call('GET', "/users/$hunterId/resume", [], $hunter);
        $this->assertSame(200, $own->status);
        $this->assertSame('application/pdf', $own->headers['Content-Type']);
        $this->assertStringStartsWith('%PDF-', (string) file_get_contents($own->filePath));

        $this->assertSame(204, $this->call('DELETE', '/me/resume', [], $hunter)->status);
        $this->assertNull($this->call('GET', '/me', [], $hunter)->data()['profile']['resume']);
        $this->assertSame(404, $this->call('GET', "/users/$hunterId/resume", [], $hunter)->status);
    }

    public function testOnlyRealPdfsWithinTheLimit(): void
    {
        [$hunter] = $this->signUp('job_hunter', 'h@example.test');
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');

        $this->assertSame(403, $this->call('POST', '/me/resume', [], $recruiter, [], $this->file($this->pdf()))->status);
        $this->assertSame(422, $this->call('POST', '/me/resume', [], $hunter)->status);
        $this->assertSame(415, $this->call('POST', '/me/resume', [], $hunter, [], $this->file("<?php echo 'x';", 'cv.pdf'))->status);
        $big = $this->pdf() . str_repeat('A', 200000);
        $this->assertSame(413, $this->call('POST', '/me/resume', [], $hunter, [], $this->file($big))->status);
    }

    public function testOnlyRecruitersWithAnApplicationCanOpenIt(): void
    {
        [$hunter, $hunterId] = $this->signUp('job_hunter', 'h@example.test');
        [$recruiter] = $this->signUp('recruiter', 'r@example.test');
        [$otherRecruiter] = $this->signUp('recruiter', 'o@example.test');
        [$otherHunter] = $this->signUp('job_hunter', 'x@example.test');
        $this->call('POST', '/me/resume', [], $hunter, [], $this->file($this->pdf()));

        $this->assertSame(404, $this->call('GET', "/users/$hunterId/resume", [], $recruiter)->status, 'No application yet');

        $job = $this->postJob($recruiter);
        $this->apply($hunter, $job['id']);
        $this->assertSame(200, $this->call('GET', "/users/$hunterId/resume", [], $recruiter)->status);
        $this->assertSame(404, $this->call('GET', "/users/$hunterId/resume", [], $otherRecruiter)->status);
        $this->assertSame(404, $this->call('GET', "/users/$hunterId/resume", [], $otherHunter)->status);

        $detail = $this->call('GET', '/applications', [], $recruiter)->data()['applications'][0];
        $profile = $this->call('GET', "/applications/{$detail['id']}", [], $recruiter)->data()['applicant_profile'];
        $this->assertSame('My CV.pdf', $profile['resume']['file_name']);
    }

    public function testFileNamesAreCleaned(): void
    {
        $this->assertSame('cv.pdf', ResumeController::cleanName('../../etc/cv.pdf'));
        $this->assertSame('Rezyume.pdf', ResumeController::cleanName('Rezyume'));
        $this->assertSame('a_b.pdf', ResumeController::cleanName('a"b.pdf'));
        $this->assertSame('resume.pdf', ResumeController::cleanName(''));
    }
}
