<?php

declare(strict_types=1);

// Sends push notifications that are still queued, for example after Firebase was briefly
// unreachable. Run it from cron every minute:
//   * * * * * php /path/to/backend/cli/send-push.php

use Shaftoli\App;
use Shaftoli\Config;

require dirname(__DIR__) . '/bootstrap.php';

$app = App::fromConfig(Config::load(dirname(__DIR__)));
$total = 0;
do {
    $sent = $app->notifier->flush(100);
    $total += $sent;
} while ($sent === 100);
echo "Sent $total push notification(s).\n";
