/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

// eslint-disable-next-line @liferay/portal/no-cross-module-deep-import
import {checkAccessibility} from '@liferay/layout-js-components-web/test/__lib__/index';

import '@testing-library/jest-dom';
import {render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {fetch, localStorage, navigate} from 'frontend-js-web';
import React from 'react';

import OmniSearch from '../src/main/resources/META-INF/resources/js/OmniSearch';
import {
	getRecentSearches,
	saveRecentSearch,
} from '../src/main/resources/META-INF/resources/js/recentSearches';

const RESULTS_URL = '/omni-search-results?p_p_id=foo';
const STORAGE_KEY = `liferay-omni-search-recent-${Liferay.ThemeDisplay.getUserId()}`;

const RESULTS_RESPONSE = [
	{
		icon: 'grid',
		omniSearchResults: [
			{
				description: 'Control Panel › Users',
				icon: 'grid',
				title: 'Users and Organizations',
				type: 'ENTRY',
				url: '/users-admin',
			},
			{
				description: 'Control Panel › Sites',
				icon: 'grid',
				title: 'Sites',
				type: 'ENTRY',
				url: '/sites-admin',
			},
			{
				description: 'Applications › Content',
				icon: 'grid',
				title: 'Content Dashboard',
				type: 'ENTRY',
				url: '/content-dashboard',
			},
			{
				description: 'Control Panel › Instance: Liferay',
				icon: 'grid',
				title: 'Instance Settings',
				type: 'ENTRY',
				url: '/instance-settings',
			},
			{
				description: 'Site Administration › People',
				icon: 'grid',
				title: 'Memberships',
				type: 'ENTRY',
				url: '/memberships',
			},
		],
		title: 'Navigation',
		type: 'SECTION',
	},
	{
		icon: 'cog',
		omniSearchResults: [
			{
				description: 'System Settings › LDAP',
				icon: 'cog',
				title: 'Authentication',
				type: 'ENTRY',
				url: '/ldap-authentication',
			},
		],
		title: 'Settings',
		type: 'SECTION',
	},
	{
		icon: 'search',
		omniSearchResults: [
			{
				description: 'Web Content',
				icon: 'web-content',
				title: 'Welcome Article',
				type: 'ENTRY',
				url: '/edit/welcome-article',
			},
			{
				description: 'Documents and Media',
				icon: 'document',
				title: 'Report.pdf',
				type: 'ENTRY',
				url: '/edit/report',
			},
		],
		title: 'Results (2)',
		type: 'SECTION',
	},
];

jest.mock('frontend-js-web', () => ({
	...(jest.requireActual('frontend-js-web') as any),
	fetch: jest.fn(),
	navigate: jest.fn(),
}));

const mockFetchResponse = (
	response: object[] = RESULTS_RESPONSE,
	asyncResponse: object[] = []
) => {
	(fetch as jest.Mock).mockImplementation((url: string) =>
		Promise.resolve({
			json: () =>
				Promise.resolve(
					url.includes('async=true') ? asyncResponse : response
				),
		})
	);
};

const openModal = async () => {
	render(<OmniSearch resultsURL={RESULTS_URL} />);

	await userEvent.click(screen.getByLabelText('omni-search'));

	return screen.findByPlaceholderText('search');
};

const getTooltip = (button: HTMLElement) => {
	const tooltip = document.createElement('div');

	tooltip.innerHTML = button.getAttribute('data-title') ?? '';

	return tooltip;
};

const searchFor = async (keywords: string) => {
	const input = await openModal();

	await userEvent.type(input, keywords);

	await waitFor(() =>
		expect(fetch).toHaveBeenCalledWith(
			expect.stringContaining(RESULTS_URL),
			expect.anything()
		)
	);

	return input;
};

describe('OmniSearch', () => {
	beforeAll(() => {
		Element.prototype.scrollIntoView = jest.fn();
	});

	beforeEach(() => {
		jest.clearAllMocks();
		mockFetchResponse();
		localStorage.removeItem(STORAGE_KEY);

		global.Liferay.Browser = {
			...(global as any).Liferay,
			isMac: () => false,
		};
	});

	it('shows the shortcut as styled keys in the button tooltip', () => {
		render(<OmniSearch resultsURL={RESULTS_URL} />);

		const button = screen.getByRole('button', {name: 'omni-search'});

		expect(button).toHaveAttribute('data-title-set-as-html');

		const tooltip = getTooltip(button);

		expect(tooltip).toHaveTextContent('omni-search');
		expect(within(tooltip).getByText('Ctrl').tagName).toBe('KBD');
		expect(within(tooltip).getByText('K').tagName).toBe('KBD');
	});

	it('opens the modal when the search button is clicked', async () => {
		const input = await openModal();

		expect(input).toBeInTheDocument();
	});

	it('opens the modal on Ctrl+K', async () => {
		render(<OmniSearch resultsURL={RESULTS_URL} />);

		await userEvent.keyboard('{Control>}k{/Control}');

		expect(
			await screen.findByPlaceholderText('search')
		).toBeInTheDocument();
	});

	it('shows no sections before a query is typed', async () => {
		await openModal();

		expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
		expect(fetch).not.toHaveBeenCalled();
	});

	it('renders sections from the backend response', async () => {
		await searchFor('settings');

		expect(await screen.findByText('Navigation')).toBeInTheDocument();
		expect(screen.getByText('Settings')).toBeInTheDocument();
		expect(screen.getByText('Results (2)')).toBeInTheDocument();
		expect(screen.getByText('Instance Settings')).toBeInTheDocument();
		expect(screen.getByText('Authentication')).toBeInTheDocument();
		expect(screen.getByText('Welcome Article')).toBeInTheDocument();
	});

	it('shows the server-provided type label under a content result', async () => {
		await searchFor('report');

		expect(await screen.findByText('Report.pdf')).toBeInTheDocument();
		expect(screen.getByText('Documents and Media')).toBeInTheDocument();
	});

	it('navigates to the server-resolved URL when a result is clicked', async () => {
		await searchFor('welcome');

		await userEvent.click(await screen.findByText('Welcome Article'));

		expect(navigate).toHaveBeenCalledWith('/edit/welcome-article');
	});

	it('opens a result from another site in a new tab', async () => {
		const windowOpen = jest
			.spyOn(window, 'open')
			.mockImplementation(() => null);

		mockFetchResponse(RESULTS_RESPONSE, [
			{
				icon: 'marketplace',
				omniSearchResults: [
					{
						description: 'One Liferay › Marketplace',
						icon: 'marketplace',
						title: 'AI Hub',
						type: 'ENTRY',
						url: 'https://one.liferay.com/p/ai-hub',
					},
				],
				title: 'One Liferay (1)',
				type: 'SECTION',
			},
		]);

		await searchFor('ai hub');

		expect(await screen.findByText('Welcome Article')).toBeInTheDocument();
		expect(await screen.findByText('opens-new-window')).toBeInTheDocument();

		await userEvent.click(screen.getByText('AI Hub'));

		expect(windowOpen).toHaveBeenCalledWith(
			'https://one.liferay.com/p/ai-hub',
			'_blank',
			'noopener'
		);
		expect(navigate).not.toHaveBeenCalled();

		windowOpen.mockRestore();
	});

	it('shows image icons as masks so they take the text color', async () => {
		const icon =
			'data:image/svg+xml,<svg xmlns="http://www.w3.org/2000/svg"/>';

		mockFetchResponse(RESULTS_RESPONSE, [
			{
				icon,
				omniSearchResults: [
					{
						description: 'GitHub',
						icon,
						title: 'liferay/liferay-portal',
						type: 'ENTRY',
						url: 'https://github.com/liferay/liferay-portal',
					},
				],
				title: 'GitHub Liferay (1)',
				type: 'SECTION',
			},
		]);

		await searchFor('portal');

		expect(
			await screen.findByText('liferay/liferay-portal')
		).toBeInTheDocument();

		const imageIcons = document.querySelectorAll<HTMLElement>(
			'.omni-search-image-icon'
		);

		expect(imageIcons).toHaveLength(2);
		expect(imageIcons[0].getAttribute('aria-hidden')).toBe('true');
		expect(imageIcons[0].style.maskImage).toContain('%22');
		expect(document.querySelector('.omni-search-modal img')).toBeNull();
	});

	it('shows the portal results without waiting for secondary sources', async () => {
		(fetch as jest.Mock).mockImplementation((url: string) =>
			url.includes('async=true')
				? new Promise(() => {})
				: Promise.resolve({
						json: () => Promise.resolve(RESULTS_RESPONSE),
					})
		);

		await searchFor('welcome');

		expect(await screen.findByText('Welcome Article')).toBeInTheDocument();
		expect(fetch).toHaveBeenCalledWith(
			expect.stringContaining('async=true'),
			expect.anything()
		);
	});

	it('waits for secondary sources before saying there are no results', async () => {
		(fetch as jest.Mock).mockImplementation((url: string) =>
			url.includes('async=true')
				? new Promise(() => {})
				: Promise.resolve({json: () => Promise.resolve([])})
		);

		await searchFor('xyznotfound');

		await waitFor(() =>
			expect(fetch).toHaveBeenCalledWith(
				expect.stringContaining('async=false'),
				expect.anything()
			)
		);

		expect(
			screen.queryByText('there-are-no-results')
		).not.toBeInTheDocument();
	});

	it('shows the no-results message when the search returns empty', async () => {
		mockFetchResponse([]);

		await searchFor('xyznotfound');

		expect(
			await screen.findByText('there-are-no-results')
		).toBeInTheDocument();
	});

	it('moves selection with arrow keys while input retains focus', async () => {
		const input = await searchFor('users');

		await screen.findByText('Users and Organizations');

		await userEvent.keyboard('{ArrowDown}{ArrowDown}');

		const options = screen.getAllByRole('option');

		expect(options[1]).toHaveClass('active');
		expect(options[1]).toHaveAttribute('aria-selected', 'true');
		expect(input).toHaveFocus();
	});

	it('activates the selected entry with Enter', async () => {
		await searchFor('users');

		await screen.findByText('Users and Organizations');

		await userEvent.keyboard('{ArrowDown}{Enter}');

		expect(navigate).toHaveBeenCalledWith('/users-admin');
	});

	it('keeps repeated entries as distinct options without key collisions', async () => {
		const consoleError = jest.spyOn(console, 'error');

		try {
			mockFetchResponse([
				{
					icon: 'cog',
					omniSearchResults: [
						{
							description: 'System Settings › User Activity',
							icon: 'cog',
							title: 'Social Activity',
							type: 'ENTRY',
							url: '/social-1',
						},
						{
							description: 'System Settings › User Activity',
							icon: 'cog',
							title: 'Social Activity',
							type: 'ENTRY',
							url: '/social-2',
						},
					],
					title: 'Settings',
					type: 'SECTION',
				},
			]);

			await searchFor('social');

			expect(await screen.findAllByRole('option')).toHaveLength(2);

			const collided = consoleError.mock.calls.some(
				(args) =>
					typeof args[0] === 'string' && args[0].includes('same key')
			);

			expect(collided).toBe(false);
		}
		finally {
			consoleError.mockRestore();
		}
	});

	it('saves the query when a search result is clicked', async () => {
		await searchFor('welcome');

		await userEvent.click(screen.getByText('Welcome Article'));

		expect(getRecentSearches()).toContain('welcome');
	});

	describe('recent searches', () => {
		beforeEach(() => {
			saveRecentSearch('blogs');
			saveRecentSearch('documents');
		});

		it('has no accessibility violations when the modal is open and has recent', async () => {
			await openModal();

			await checkAccessibility({
				bestPractices: true,
				context: document.body,
			});
		});

		it('shows saved searches when the modal opens with an empty query', async () => {
			await openModal();

			expect(screen.getByText('recent-searches')).toBeInTheDocument();
			expect(screen.getByText('documents')).toBeInTheDocument();
			expect(screen.getByText('blogs')).toBeInTheDocument();
		});

		it('fills the input when a recent search is clicked', async () => {
			const input = await openModal();

			expect(input).toHaveValue('');

			await userEvent.click(screen.getByText('documents'));

			expect(input).toHaveValue('documents');
		});

		it('removes a recent search when its delete button is clicked', async () => {
			await openModal();

			await userEvent.click(
				within(
					screen.getByText('documents').closest('li') as HTMLElement
				).getByRole('button', {hidden: true})
			);

			expect(screen.queryByText('documents')).not.toBeInTheDocument();
			expect(screen.getByText('blogs')).toBeInTheDocument();
		});

		it('focuses the delete button when Tab is pressed on a focused recent search', async () => {
			const input = await openModal();

			await userEvent.keyboard('{ArrowDown}');
			await userEvent.type(input, '{Tab}');

			await waitFor(() =>
				expect(
					within(
						screen
							.getByText('documents')
							.closest('li') as HTMLElement
					).getByRole('button', {hidden: true})
				).toHaveFocus()
			);
		});

		it('moves selection down and refocuses the input when ArrowDown is pressed on the delete button', async () => {
			const input = await openModal();

			await userEvent.keyboard('{ArrowDown}');
			await userEvent.type(input, '{Tab}');

			const deleteButton = within(
				screen.getByText('documents').closest('li') as HTMLElement
			).getByRole('button', {hidden: true});

			await waitFor(() => expect(deleteButton).toHaveFocus());

			await userEvent.keyboard('{ArrowDown}');

			expect(input).toHaveFocus();

			const options = screen.getAllByRole('option');

			expect(options[1]).toHaveClass('active');
		});

		it('returns focus to the input after a recent search is deleted via the delete button', async () => {
			const input = await openModal();

			await userEvent.keyboard('{ArrowDown}');
			await userEvent.type(input, '{Tab}');

			const deleteButton = within(
				screen.getByText('documents').closest('li') as HTMLElement
			).getByRole('button', {hidden: true});

			await waitFor(() => expect(deleteButton).toHaveFocus());

			await userEvent.click(deleteButton);

			await waitFor(() => expect(input).toHaveFocus());
		});
	});
});
