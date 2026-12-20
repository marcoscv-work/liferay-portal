/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.product.navigation.omni.search.web.internal.configuration;

import aQute.bnd.annotation.metatype.Meta;

import com.liferay.portal.configuration.metatype.annotations.ExtendedAttributeDefinition;
import com.liferay.portal.configuration.metatype.annotations.ExtendedObjectClassDefinition;

/**
 * @author Marcos Castro
 */
@ExtendedObjectClassDefinition(
	category = "search", factoryInstanceLabelAttribute = "name",
	scope = ExtendedObjectClassDefinition.Scope.COMPANY
)
@Meta.OCD(
	factory = true,
	id = "com.liferay.product.navigation.omni.search.web.internal.configuration.RemoteOmniSearchSourceConfiguration",
	localization = "content/Language",
	name = "omni-search-remote-source-configuration-name"
)
public interface RemoteOmniSearchSourceConfiguration {

	@Meta.AD(name = "description", required = false)
	public String description();

	@Meta.AD(
		deflt = "globe", description = "omni-search-remote-source-icon-help",
		name = "icon", required = false
	)
	public String icon();

	@Meta.AD(
		deflt = "items", description = "items-path-help", name = "items-path",
		required = false
	)
	public String itemsPath();

	@ExtendedAttributeDefinition(requiredInput = true)
	@Meta.AD(name = "name")
	public String name();

	@Meta.AD(
		deflt = "0", description = "omni-search-remote-source-priority-help",
		name = "priority", required = false
	)
	public int priority();

	@ExtendedAttributeDefinition(requiredInput = true)
	@Meta.AD(description = "search-url-help", name = "search-url")
	public String searchURL();

	@Meta.AD(
		deflt = "1500", description = "omni-search-remote-source-timeout-help",
		name = "timeout", required = false
	)
	public int timeout();

	@Meta.AD(
		deflt = "name", description = "title-path-help", name = "title-path",
		required = false
	)
	public String titlePath();

	@Meta.AD(
		deflt = "totalCount", description = "total-count-path-help",
		name = "total-count-path", required = false
	)
	public String totalCountPath();

	@ExtendedAttributeDefinition(requiredInput = true)
	@Meta.AD(description = "url-template-help", name = "url-template")
	public String urlTemplate();

}