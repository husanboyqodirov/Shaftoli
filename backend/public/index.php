<?php

declare(strict_types=1);

// Every request to the API comes through here. Point the web server's document root at this folder.

use Shaftoli\App;
use Shaftoli\Config;
use Shaftoli\Http\Request;

require dirname(__DIR__) . '/bootstrap.php';

$config = Config::load(dirname(__DIR__));
ini_set('display_errors', $config->bool('APP_DEBUG') ? '1' : '0');

$app = App::fromConfig($config);
$app->handle(Request::fromGlobals())->send();

// Send queued push notifications after the response has reached the phone.
if (function_exists('fastcgi_finish_request')) {
    fastcgi_finish_request();
}
try {
    $app->notifier->flush(50);
} catch (Throwable $e) {
    error_log('Shaftoli push: ' . $e->getMessage());
}
