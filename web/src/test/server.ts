import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';

// Quiet defaults for the reads every screen makes (planner, signed-in user); tests override them.
export const server = setupServer(
  http.get('*/api/planner', ({ request }) =>
    HttpResponse.json({
      weekStart: new URL(request.url).searchParams.get('weekStart'),
      events: [],
      items: [],
    }),
  ),
  http.get('*/api/tasks/:id/scheduled-items', () => HttpResponse.json([])),
  http.get('*/api/auth/me', () =>
    HttpResponse.json({ id: 'user-1', name: 'Ana Souza', email: 'ana@example.test' }),
  ),
);
