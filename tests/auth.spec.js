import { test, expect } from '@playwright/test';

test.setTimeout(60000);

test('Nano signup, session persistence, role guard, logout and wrong password', async ({ page }) => {
  const email = 'nano-' + Date.now() + '@example.test';
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('http://127.0.0.1:5173/');
  await page.getByRole('button', { name: 'Get Started', exact: true }).first().click();
  await page.getByLabel('Full Name').fill('Browser Student');
  await page.getByLabel('Email Address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill('browser-test-password');
  await page.getByRole('button', { name: 'Join Nano Student Tier' }).click();
  await expect(page).toHaveURL(/student-hub$/);
  await expect(page.getByRole('heading', { name: 'Welcome, Browser Student' })).toBeVisible();
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Welcome, Browser Student' })).toBeVisible();
  await page.goto('http://127.0.0.1:5173/client-portal');
  await expect(page.getByRole('heading', { name: 'Access denied' })).toBeVisible();
  await page.goto('http://127.0.0.1:5173/admin');
  await expect(page.getByRole('heading', { name: 'Access denied' })).toBeVisible();
  await page.getByRole('button', { name: /Browser Student/ }).click();
  await page.getByRole('button', { name: 'Sign Out', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Admin Portal' })).toBeVisible();
  await page.getByRole('button', { name: 'Sign In', exact: true }).first().click();
  await page.getByLabel('Email Address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill('incorrect-password');
  await page.locator('form').getByRole('button', { name: 'Sign In', exact: true }).click();
  await expect(page.getByRole('alert')).toHaveText(/Invalid credentials/);
});

test('Pro signup uses database profile and cannot access student portal', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('http://127.0.0.1:5173/');
  await page.getByRole('button', { name: 'Get Started', exact: true }).first().click();
  await page.getByRole('button', { name: /Pro Tier/ }).click();
  await page.getByLabel('Full Name').fill('Browser Client');
  await page.getByLabel('Company').fill('Test Company');
  await page.getByLabel('Email Address').fill('pro-' + Date.now() + '@example.test');
  await page.getByLabel('Password', { exact: true }).fill('browser-test-password');
  await page.getByRole('button', { name: 'Join Pro Client Tier' }).click();
  await expect(page).toHaveURL(/client-portal$/);
  await expect(page.getByRole('heading', { name: 'Test Company' })).toBeVisible();
  await page.goto('http://127.0.0.1:5173/student-hub');
  await expect(page.getByRole('heading', { name: 'Access denied' })).toBeVisible();
});
