<?php

declare(strict_types=1);

namespace Shaftoli\Http;

/** Matches a method and path such as /jobs/{id} to a handler. */
final class Router
{
    /** @var list<array{string, string, callable}> */
    private array $routes = [];

    public function add(string $method, string $pattern, callable $handler): void
    {
        $regex = '#^' . preg_replace('#\{(\w+)\}#', '(?P<$1>[^/]+)', rtrim($pattern, '/') ?: '/') . '$#';
        $this->routes[] = [strtoupper($method), $regex, $handler];
    }

    public function dispatch(Request $request): Response
    {
        $path = rtrim($request->path, '/') ?: '/';
        $allowed = [];
        foreach ($this->routes as [$method, $regex, $handler]) {
            if (!preg_match($regex, $path, $matches)) {
                continue;
            }
            if ($method !== $request->method) {
                $allowed[] = $method;
                continue;
            }
            $request->params = array_filter($matches, 'is_string', ARRAY_FILTER_USE_KEY);
            return $handler($request);
        }
        if ($allowed !== []) {
            $response = Response::error(405, 'method_not_allowed', 'This method is not allowed here.');
            $response->headers['Allow'] = implode(', ', array_unique($allowed));
            return $response;
        }
        return Response::error(404, 'not_found', 'No such endpoint.');
    }
}
