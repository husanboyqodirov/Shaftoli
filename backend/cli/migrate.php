<?php

declare(strict_types=1);

// Creates or updates the database tables:  php cli/migrate.php

use Shaftoli\Config;
use Shaftoli\Database;
use Shaftoli\Migrator;

require dirname(__DIR__) . '/bootstrap.php';

$config = Config::load(dirname(__DIR__));
$migrator = new Migrator(Database::connect($config), dirname(__DIR__) . '/database/migrations');
$applied = $migrator->migrate();
echo $applied === [] ? "The database is up to date.\n" : 'Applied: ' . implode(', ', $applied) . "\n";
