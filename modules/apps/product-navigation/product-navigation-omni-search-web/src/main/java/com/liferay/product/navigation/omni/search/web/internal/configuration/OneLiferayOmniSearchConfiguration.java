/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.product.navigation.omni.search.web.internal.configuration;

import aQute.bnd.annotation.metatype.Meta;

import com.liferay.portal.configuration.metatype.annotations.ExtendedObjectClassDefinition;

/**
 * @author Marcos Castro
 */
@ExtendedObjectClassDefinition(
	category = "search", scope = ExtendedObjectClassDefinition.Scope.COMPANY
)
@Meta.OCD(
	id = "com.liferay.product.navigation.omni.search.web.internal.configuration.OneLiferayOmniSearchConfiguration",
	localization = "content/Language",
	name = "one-liferay-omni-search-configuration-name"
)
public interface OneLiferayOmniSearchConfiguration {

	@Meta.AD(
		deflt = "LIFERAY_ONE_CHANNEL", name = "channel-external-reference-code",
		required = false
	)
	public String channelExternalReferenceCode();

	@Meta.AD(deflt = "false", name = "enabled", required = false)
	public boolean enabled();

	@Meta.AD(deflt = "1500", name = "timeout-in-milliseconds", required = false)
	public int timeout();

	@Meta.AD(deflt = "https://one.liferay.com", name = "url", required = false)
	public String url();

}