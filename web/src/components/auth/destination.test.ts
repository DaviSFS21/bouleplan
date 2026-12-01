import { describe, expect, it } from 'vitest';
import { safeDestination } from './destination';

describe('safeDestination', () => {
  it.each([
    ['/semana?semana=2026-11-16', '/semana?semana=2026-11-16'],
    ['/introspecto', '/introspecto'],
    ['/', '/'],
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
  ])('falls back to the board for %s', (requested) => {
    expect(safeDestination(requested)).toBe('/');
  });
});
