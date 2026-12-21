<?php

declare(strict_types=1);

namespace Shaftoli\Tests;

use PHPUnit\Framework\TestCase as BaseTestCase;
use Shaftoli\Migrator;
use Shaftoli\Support\Validator;

final class SupportTest extends BaseTestCase
{
    public function testMoneyParsing(): void
    {
        $this->assertSame(4500.0, Validator::parseMoney('4500'));
        $this->assertSame(4500.5, Validator::parseMoney('4,500.50'));
        $this->assertNull(Validator::parseMoney('  '));
        $this->assertFalse(Validator::parseMoney('-1'));
        $this->assertFalse(Validator::parseMoney('1.234'));
        $this->assertFalse(Validator::parseMoney('lots'));
    }

    public function testPasswordRulesMatchTheApp(): void
    {
        $check = function (string $password): bool {
            $v = new Validator();
            $v->password('p', $password);
            try {
                $v->check();
                return true;
            } catch (\Shaftoli\Http\HttpError) {
                return false;
            }
        };
        $this->assertTrue($check('secret123'));
        $this->assertTrue($check('парол1234'));
        $this->assertFalse($check('short1'));
        $this->assertFalse($check('onlyletters'));
        $this->assertFalse($check('12345678'));
    }

    public function testMigrationFileSplitsIntoStatements(): void
    {
        $sql = "-- comment; with semicolon\nCREATE TABLE a (x INT);\n\nCREATE TABLE b (\n  y INT -- inline\n);\n";
        $this->assertSame(["CREATE TABLE a (x INT)", "CREATE TABLE b (\n  y INT -- inline\n)"], Migrator::statements($sql));
        $schema = (string) file_get_contents(dirname(__DIR__) . '/database/migrations/001_initial_schema.sql');
        $this->assertCount(16, Migrator::statements($schema));
    }
}
