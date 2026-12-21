<?php

declare(strict_types=1);

// Loads the backend's classes. Works with or without Composer, so the API can run on plain
// shared hosting where only PHP and MySQL are available.
if (is_file(__DIR__ . '/vendor/autoload.php')) {
    require __DIR__ . '/vendor/autoload.php';
} else {
    spl_autoload_register(static function (string $class): void {
        $prefix = 'Shaftoli\\';
        if (str_starts_with($class, $prefix)) {
            $file = __DIR__ . '/src/' . str_replace('\\', '/', substr($class, strlen($prefix))) . '.php';
            if (is_file($file)) {
                require $file;
            }
        }
    });
}

date_default_timezone_set('UTC');
