import { test, expect } from '@playwright/test';

test.setTimeout(120000);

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

test('Pro signup, project submission, admin review, and role boundary', async ({ page, browser }) => {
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
  const title = 'Software request ' + Date.now();
  await page.getByLabel('Project title').fill(title);
  await page.getByLabel('Project description').fill('Build a customer dashboard.');
  await page.getByLabel('Budget in INR (optional)').fill('50000');
  await page.getByRole('button', { name: 'Submit Project Request' }).click();
  const card = page.getByTestId('project-request').filter({ hasText: title });
  await expect(card).toContainText('Submitted');
  await page.reload();
  await expect(card).toContainText('Build a customer dashboard.');

  const admin = await browser.newPage({ reducedMotion: 'reduce' });
  try {
    await admin.goto('http://127.0.0.1:5173/');
    await admin.getByRole('button', { name: 'Sign In', exact: true }).first().click();
    await admin.getByLabel('Email Address').fill('ci-admin@example.test');
    await admin.getByLabel('Password', { exact: true }).fill('ci-admin-integration-password');
    await admin.locator('form').getByRole('button', { name: 'Sign In', exact: true }).click();
    await expect(admin).toHaveURL(/admin$/);
    const reviewCard = admin.getByTestId('project-request').filter({ hasText: title });
    await expect(reviewCard).toContainText('Test Company');
    await reviewCard.getByRole('button', { name: 'Start Review' }).click();
    await expect(reviewCard).toContainText('Under review');
    await reviewCard.getByLabel('Feedback visible to client').fill('Discovery call next.');
    await reviewCard.getByRole('button', { name: 'Accept Request' }).click();
    await expect(reviewCard).toContainText('Accepted');
    await page.getByRole('button', { name: 'Refresh', exact: true }).click();
    await expect(card).toContainText('Accepted');
    await expect(card).toContainText('Discovery call next.');
    await reviewCard.getByRole('button', { name: 'Start Project' }).click();
    await expect(reviewCard).toContainText('Project started');
    const project = admin.getByTestId('active-project').filter({ hasText: title });
    await expect(project).toBeVisible();
    await project.getByLabel('Milestone title').fill('Design review');
    await project.getByLabel('Milestone description').fill('Approve the initial screens.');
    await project.getByRole('button', { name: 'Add Milestone' }).click();
    const milestone = project.getByTestId('milestone').filter({ hasText: 'Design review' });
    await expect(milestone).toContainText('To do');
    await milestone.getByRole('button', { name: 'Start Milestone' }).click();
    await expect(milestone).toContainText('In progress');
    await milestone.getByLabel('Update notes (visible to client)').fill('Design approved.');
    await milestone.getByRole('button', { name: 'Complete Milestone' }).click();
    await expect(milestone).toContainText('Completed');
    await expect(project.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '100');
    await page.getByRole('button', { name: 'Refresh projects' }).click();
    const clientProject = page.getByTestId('active-project').filter({ hasText: title });
    await expect(clientProject.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '100');
    await expect(clientProject).toContainText('Design approved.');
  } finally {
    await admin.close();
  }
  await page.goto('http://127.0.0.1:5173/student-hub');
  await expect(page.getByRole('heading', { name: 'Access denied' })).toBeVisible();
});
