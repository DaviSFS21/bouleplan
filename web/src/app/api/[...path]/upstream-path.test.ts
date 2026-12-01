import { describe, expect, it } from 'vitest';
import { isManagementPath, normalizeApiPath, upstreamPath } from './upstream-path';

describe('normalizeApiPath', () => {
  it.each([
    ['/initiatives/42', ['initiatives', '42']],
    ['//initiatives///42/', ['initiatives', '42']],
    ['/a/./b/../c', ['a', 'c']],
    ['/%71/openapi', ['q', 'openapi']],
    ['/q%2Fopenapi', ['q', 'openapi']],
    ['/%2571/openapi', ['q', 'openapi']],
    ['/q;x/openapi', ['q', 'openapi']],
    ['/q%5Copenapi', ['q', 'openapi']],
    ['/foo/../q/dev', ['q', 'dev']],
    ['/q/health;x/../dev', ['q', 'dev']],
    ['/..', []],
  ])('reads %s as %j', (path, expected) => {
    expect(normalizeApiPath(path)).toEqual(expected);
  });

  it.each(['/%E0%A4%A', '/%25252525252571'])('cannot read %s', (path) => {
    expect(normalizeApiPath(path)).toBeNull();
  });
});

describe('isManagementPath', () => {
  it.each([[['q', 'openapi']], [['Q', 'dev']], [['q']], [['q', 'health-ui']], [['q', 'metrics']]])(
    'blocks %j',
    (segments) => {
      expect(isManagementPath(segments)).toBe(true);
    },
  );

  it.each([[['q', 'health']], [['q', 'health', 'ready']], [['initiatives']], [[]], [['quiz']]])(
    'lets %j through',
    (segments) => {
      expect(isManagementPath(segments)).toBe(false);
    },
  );
});

describe('upstreamPath', () => {
  it('encodes each segment again', () => {
    expect(upstreamPath(['initiatives', 'a b'], false)).toBe('/initiatives/a%20b');
  });

  it('keeps a trailing slash, but never on the root', () => {
    expect(upstreamPath(['auth'], true)).toBe('/auth/');
    expect(upstreamPath([], true)).toBe('/');
  });
});
