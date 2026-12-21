<?php

declare(strict_types=1);

namespace Shaftoli\Push;

interface PushSender
{
    public const OK = 'ok';
    /** The app was uninstalled or the token expired: forget the device. */
    public const INVALID_TOKEN = 'invalid_token';
    /** A temporary problem: try again later. */
    public const RETRY = 'retry';

    /**
     * Sends one data message to one device.
     *
     * @param array<string, string> $data
     * @return array{0: string, 1: string}  One of the constants above, and an error message
     */
    public function send(string $deviceToken, array $data): array;
}
