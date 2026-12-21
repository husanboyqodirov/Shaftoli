<?php

declare(strict_types=1);

namespace Shaftoli;

/** Applies database/migrations/*.sql in name order, each once, and records what ran. */
final class Migrator
{
    public function __construct(private Database $db, private string $directory)
    {
    }

    /** @return list<string> Names of the migrations applied now */
    public function migrate(): array
    {
        $this->db->run(
            'CREATE TABLE IF NOT EXISTS schema_migrations (
                name VARCHAR(190) NOT NULL PRIMARY KEY,
                applied_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci'
        );
        $done = array_column($this->db->all('SELECT name FROM schema_migrations'), 'name');

        $files = glob(rtrim($this->directory, '/') . '/*.sql') ?: [];
        sort($files, SORT_STRING);
        $applied = [];
        foreach ($files as $file) {
            $name = basename($file);
            if (in_array($name, $done, true)) {
                continue;
            }
            // MySQL commits table changes as it goes, so each statement runs on its own.
            foreach (self::statements((string) file_get_contents($file)) as $statement) {
                $this->db->pdo()->exec($statement);
            }
            $this->db->run('INSERT INTO schema_migrations (name) VALUES (?)', [$name]);
            $applied[] = $name;
        }
        return $applied;
    }

    /** Splits a SQL file on semicolons at the end of a line, dropping comment lines. */
    public static function statements(string $sql): array
    {
        $lines = array_filter(
            preg_split('/\R/', $sql) ?: [],
            fn (string $line) => !str_starts_with(ltrim($line), '--')
        );
        $parts = preg_split('/;\s*$/m', implode("\n", $lines)) ?: [];
        return array_values(array_filter(array_map('trim', $parts), fn (string $s) => $s !== ''));
    }

    /** Drops every table. Used only by the test suite on its own database. */
    public function reset(): void
    {
        $this->db->pdo()->exec('SET FOREIGN_KEY_CHECKS = 0');
        foreach ($this->db->all('SHOW TABLES') as $row) {
            $table = (string) array_values($row)[0];
            $this->db->pdo()->exec('DROP TABLE IF EXISTS `' . str_replace('`', '', $table) . '`');
        }
        $this->db->pdo()->exec('SET FOREIGN_KEY_CHECKS = 1');
    }
}
