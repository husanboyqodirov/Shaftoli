<?php

declare(strict_types=1);

namespace Shaftoli;

/**
 * Search criteria for vacancies. The same SQL is used for the search screen and for job alerts,
 * so a saved search always matches exactly what the person saw when they saved it.
 */
final class JobSearch
{
    /** Text fields searched by the keyword box, like the app's old on-device search. */
    private const TEXT_COLUMNS = ['title', 'company', 'description', 'skills', 'category', 'address', 'state', 'country'];

    public function __construct(
        public readonly string $query = '',
        public readonly string $field = '',
        public readonly string $education = '',
        public readonly string $country = '',
        public readonly string $state = '',
        public readonly ?float $salaryMin = null,
        public readonly ?float $salaryMax = null,
    ) {
    }

    public static function fromSavedSearch(array $row): self
    {
        return new self(
            (string) $row['query'],
            (string) $row['field'],
            (string) $row['education'],
            (string) $row['country'],
            (string) $row['state'],
            $row['salary_min'] === null ? null : (float) $row['salary_min'],
            $row['salary_max'] === null ? null : (float) $row['salary_max'],
        );
    }

    public function isEmpty(): bool
    {
        return $this->query === '' && $this->field === '' && $this->education === ''
            && $this->country === '' && $this->state === ''
            && $this->salaryMin === null && $this->salaryMax === null;
    }

    /**
     * SQL conditions for a query on the table aliased as "j".
     *
     * @return array{0: list<string>, 1: array<string, mixed>}
     */
    public function conditions(): array
    {
        $where = [];
        $params = [];
        $words = preg_split('/\s+/u', mb_strtolower($this->query), -1, PREG_SPLIT_NO_EMPTY) ?: [];
        foreach (array_slice($words, 0, 10) as $i => $word) {
            $like = '%' . addcslashes($word, '%_\\') . '%';
            $any = [];
            foreach (self::TEXT_COLUMNS as $c => $column) {
                $name = "q{$i}_{$c}";
                $any[] = "j.$column LIKE :$name";
                $params[$name] = $like;
            }
            $where[] = '(' . implode(' OR ', $any) . ')';
        }
        if ($this->field !== '') {
            $where[] = 'j.field = :field';
            $params['field'] = $this->field;
        }
        if ($this->education !== '') {
            $where[] = 'j.education = :education';
            $params['education'] = $this->education;
        }
        if ($this->country !== '') {
            $where[] = 'j.country = :country';
            $params['country'] = $this->country;
        }
        if ($this->state !== '') {
            $where[] = 'j.state LIKE :state';
            $params['state'] = '%' . addcslashes($this->state, '%_\\') . '%';
        }
        if ($this->salaryMin !== null) {
            $where[] = 'j.salary >= :salary_min';
            $params['salary_min'] = (string) $this->salaryMin;
        }
        if ($this->salaryMax !== null) {
            $where[] = 'j.salary <= :salary_max';
            $params['salary_max'] = (string) $this->salaryMax;
        }
        return [$where, $params];
    }
}
