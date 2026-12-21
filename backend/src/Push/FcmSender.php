<?php

declare(strict_types=1);

namespace Shaftoli\Push;

use RuntimeException;

/**
 * Sends push notifications through the Firebase Cloud Messaging HTTP v1 API.
 *
 * It signs in with a Firebase service account (the JSON key from Firebase console, Project settings,
 * Service accounts) and caches the access token for its hour of validity. Messages are data-only,
 * so the app decides how each notification looks and what tapping it opens.
 */
final class FcmSender implements PushSender
{
    private const SCOPE = 'https://www.googleapis.com/auth/firebase.messaging';

    private array $account;

    /** @var callable(string, string, array<string>, string): array{0: int, 1: string} */
    private $http;

    /**
     * @param callable|null $http  fn(method, url, headers, body) => [status, body]; curl by default
     */
    public function __construct(string $serviceAccountFile, private string $cacheFile, ?callable $http = null)
    {
        $json = is_file($serviceAccountFile) ? json_decode((string) file_get_contents($serviceAccountFile), true) : null;
        if (!is_array($json) || empty($json['project_id']) || empty($json['client_email']) || empty($json['private_key'])) {
            throw new RuntimeException('The Firebase service account file is missing or not valid: ' . $serviceAccountFile);
        }
        $this->account = $json;
        $this->http = $http ?? self::curl(...);
    }

    public function send(string $deviceToken, array $data): array
    {
        try {
            $accessToken = $this->accessToken();
        } catch (RuntimeException $e) {
            return [self::RETRY, $e->getMessage()];
        }

        $message = [
            'message' => [
                'token' => $deviceToken,
                'data' => array_map('strval', $data),
                'android' => ['priority' => 'high', 'ttl' => '86400s'],
            ],
        ];
        $url = 'https://fcm.googleapis.com/v1/projects/' . rawurlencode($this->account['project_id']) . '/messages:send';
        [$status, $body] = ($this->http)('POST', $url, [
            'Authorization: Bearer ' . $accessToken,
            'Content-Type: application/json; charset=utf-8',
        ], json_encode($message, JSON_UNESCAPED_UNICODE));

        if ($status === 200) {
            return [self::OK, ''];
        }
        $error = json_decode($body, true)['error'] ?? [];
        $fcmCode = '';
        foreach ($error['details'] ?? [] as $detail) {
            $fcmCode = $detail['errorCode'] ?? $fcmCode;
        }
        $summary = trim("$status $fcmCode " . ($error['message'] ?? ''));
        if ($status === 404 || $fcmCode === 'UNREGISTERED' || ($status === 400 && $fcmCode === 'INVALID_ARGUMENT')) {
            return [self::INVALID_TOKEN, $summary];
        }
        if ($status === 401) {
            @unlink($this->cacheFile);
        }
        return [self::RETRY, $summary];
    }

    /** Builds the signed JWT that is exchanged for an access token. Public for tests. */
    public function signedAssertion(int $now): string
    {
        $encode = fn (array $part) => rtrim(strtr(base64_encode(json_encode($part)), '+/', '-_'), '=');
        $unsigned = $encode(['alg' => 'RS256', 'typ' => 'JWT']) . '.' . $encode([
            'iss' => $this->account['client_email'],
            'scope' => self::SCOPE,
            'aud' => $this->account['token_uri'] ?? 'https://oauth2.googleapis.com/token',
            'iat' => $now,
            'exp' => $now + 3600,
        ]);
        if (!openssl_sign($unsigned, $signature, $this->account['private_key'], OPENSSL_ALGO_SHA256)) {
            throw new RuntimeException('Could not sign the Firebase token request.');
        }
        return $unsigned . '.' . rtrim(strtr(base64_encode($signature), '+/', '-_'), '=');
    }

    private function accessToken(): string
    {
        $cached = is_file($this->cacheFile) ? json_decode((string) file_get_contents($this->cacheFile), true) : null;
        if (is_array($cached) && ($cached['expires_at'] ?? 0) > time() + 60 && !empty($cached['token'])) {
            return $cached['token'];
        }
        $now = time();
        [$status, $body] = ($this->http)(
            'POST',
            $this->account['token_uri'] ?? 'https://oauth2.googleapis.com/token',
            ['Content-Type: application/x-www-form-urlencoded'],
            http_build_query([
                'grant_type' => 'urn:ietf:params:oauth:grant-type:jwt-bearer',
                'assertion' => $this->signedAssertion($now),
            ])
        );
        $json = json_decode($body, true);
        if ($status !== 200 || empty($json['access_token'])) {
            throw new RuntimeException("Firebase sign-in failed ($status)");
        }
        @mkdir(dirname($this->cacheFile), 0770, true);
        file_put_contents($this->cacheFile, json_encode([
            'token' => $json['access_token'],
            'expires_at' => $now + (int) ($json['expires_in'] ?? 3600),
        ]), LOCK_EX);
        @chmod($this->cacheFile, 0600);
        return $json['access_token'];
    }

    /** @return array{0: int, 1: string} */
    private static function curl(string $method, string $url, array $headers, string $body): array
    {
        $ch = curl_init($url);
        curl_setopt_array($ch, [
            CURLOPT_CUSTOMREQUEST => $method,
            CURLOPT_HTTPHEADER => $headers,
            CURLOPT_POSTFIELDS => $body,
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_CONNECTTIMEOUT => 5,
            CURLOPT_TIMEOUT => 10,
        ]);
        $response = curl_exec($ch);
        $status = (int) curl_getinfo($ch, CURLINFO_RESPONSE_CODE);
        $error = curl_error($ch);
        curl_close($ch);
        if ($response === false) {
            return [0, json_encode(['error' => ['message' => $error]])];
        }
        return [$status, (string) $response];
    }
}
