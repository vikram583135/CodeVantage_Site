export class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

export async function apiRequest(path, options = {}) {
  let response;
  try {
    response = await fetch(path, { ...options, credentials: 'same-origin', headers: {
      Accept: 'application/json', ...options.headers
    } });
  } catch {
    throw new ApiError(0, 'The server is unavailable. Please try again.');
  }
  if (!response.ok) {
    const message = {
      400: 'Check the information you entered and try again.',
      401: 'Invalid credentials or session expired.',
      403: 'Access denied. Please refresh and try again.',
      409: path === '/api/auth/register' ? 'An account already exists for that email.' : 'The request has changed or this action is not permitted. Refresh and try again.',
      413: 'The selected file is too large.',
      503: 'Required service is unavailable. Please try again later.',
      429: 'Too many requests. Please wait and try again.'
    }[response.status] || 'The server could not complete your request.';
    throw new ApiError(response.status, message);
  }
  if (response.status === 204 || response.status === 202) return null;
  if (!response.headers.get('content-type')?.includes('application/json')) {
    throw new ApiError(0, 'The authentication server is unavailable.');
  }
  return response.json();
}

export async function authMutation(path, body) {
  const csrf = await apiRequest('/api/auth/csrf');
  return apiRequest(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
    ...(body !== undefined ? { body: JSON.stringify(body) } : {})
  });
}

export async function authUpload(path, body) {
  const csrf = await apiRequest('/api/auth/csrf');
  return apiRequest(path, { method: 'POST', headers: { [csrf.headerName]: csrf.token }, body });
}
