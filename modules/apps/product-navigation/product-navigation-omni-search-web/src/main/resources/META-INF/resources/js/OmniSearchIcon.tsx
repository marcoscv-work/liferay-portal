/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

import ClayIcon from '@clayui/icon';
import classNames from 'classnames';
import React from 'react';

const IMAGE_ICON_REGEXP = /^(data:image\/|https:\/\/)/;

export default function OmniSearchIcon({
	className,
	icon,
}: {
	className?: string;
	icon: string;
}) {
	if (!IMAGE_ICON_REGEXP.test(icon)) {
		return <ClayIcon className={className} symbol={icon} />;
	}

	// Use the image as a mask so that it takes the text color, like the Clay
	// icons, in every color scheme and contrast mode

	const maskImage = `url("${icon.replace(/["\\\n\r]/g, (character) =>
		encodeURIComponent(character)
	)}")`;

	return (
		<span
			aria-hidden="true"
			className={classNames(
				'lexicon-icon omni-search-image-icon',
				className
			)}
			style={{WebkitMaskImage: maskImage, maskImage}}
		/>
	);
}
