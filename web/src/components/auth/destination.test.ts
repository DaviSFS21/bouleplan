import { describe, expect, it } from 'vitest';
import { safeDestination } from './destination';

describe('safeDestination', () => {
  it.each([
    ['/semana?semana=2026-11-16', '/semana?semana=2026-11-16'],
    ['/introspecto', '/introspecto'],
    ['/', '/'],
    ['/semana#hoje', '/semana#hoje'],
    ['/%2F/evil.example', '/%2F/evil.example'],
    ['/a/../semana', '/semana'],
    ['/se\tmana', '/semana'],
  ])('keeps the app path %s', (requested, expected) => {
    expect(safeDestination(requested)).toBe(expected);
  });

  it.each([
    null,
    '',
    'https://evil.example/',
    '//evil.example/',
    '/\\evil.example',
    'semana',
    '/entrar',
    '/entrar?erro=convite',
    '/entrar/confirmar?token=x',
    '/\t/evil.example/phish',
    '/\r/evil.example',
    '/\n/evil.example',
    '/\\evil.example',
    '/\\/evil.example',
    '/\t\\evil.example',
    'javascript:alert(1)',
    'http:evil.example',
  ])('falls back to the board for %s', (requested) => {
    expect(safeDestination(requested)).toBe('/');
  });
});
