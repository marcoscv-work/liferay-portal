/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import React from 'react';

import OmniSearchIcon from './OmniSearchIcon';

export default function OmniSearchResultHeader({
	icon,
	label,
}: {
	icon: string;
	label: string;
}) {
	return (
		<div className="omni-search-section-header text-secondary">
			<OmniSearchIcon className="c-mr-2" icon={icon} />

			<span className="text-uppercase">{label}</span>
		</div>
	);
}
