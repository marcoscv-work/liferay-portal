/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.product.navigation.omni.search.web.internal.portlet.action;

import com.liferay.osgi.service.tracker.collections.list.ServiceTrackerList;
import com.liferay.osgi.service.tracker.collections.list.ServiceTrackerListFactory;
import com.liferay.osgi.service.tracker.collections.map.PropertyServiceReferenceComparator;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.portlet.JSONPortletResponseUtil;
import com.liferay.portal.kernel.portlet.LiferayPortletRequest;
import com.liferay.portal.kernel.portlet.LiferayPortletResponse;
import com.liferay.portal.kernel.portlet.bridges.mvc.BaseMVCResourceCommand;
import com.liferay.portal.kernel.portlet.bridges.mvc.MVCResourceCommand;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ParamUtil;
import com.liferay.portal.kernel.util.Portal;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.portal.kernel.util.WebKeys;
import com.liferay.product.navigation.omni.search.OmniSearchResult;
import com.liferay.product.navigation.omni.search.OmniSearchResultProvider;
import com.liferay.product.navigation.omni.search.web.internal.constants.ProductNavigationOmniSearchPortletKeys;

import jakarta.portlet.ResourceRequest;
import jakarta.portlet.ResourceResponse;

import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.osgi.framework.BundleContext;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;

/**
 * @author Marcos Castro
 * @author Thiago Buarque
 */
@Component(
	property = {
		"jakarta.portlet.name=" + ProductNavigationOmniSearchPortletKeys.PRODUCT_NAVIGATION_OMNI_SEARCH,
		"mvc.command.name=/omni_search/omni_search_results"
	},
	service = MVCResourceCommand.class
)
public class OmniSearchResultsMVCResourceCommand
	extends BaseMVCResourceCommand {

	@Activate
	protected void activate(BundleContext bundleContext) {
		_asyncServiceTrackerList = _openServiceTrackerList(
			bundleContext, _ASYNC_FILTER_STRING);
		_serviceTrackerList = _openServiceTrackerList(
			bundleContext, "(!" + _ASYNC_FILTER_STRING + ")");
	}

	@Deactivate
	protected void deactivate() {
		_asyncServiceTrackerList.close();
		_serviceTrackerList.close();
	}

	@Override
	protected void doServeResource(
			ResourceRequest resourceRequest, ResourceResponse resourceResponse)
		throws Exception {

		ThemeDisplay themeDisplay = (ThemeDisplay)resourceRequest.getAttribute(
			WebKeys.THEME_DISPLAY);

		LiferayPortletRequest liferayPortletRequest =
			_portal.getLiferayPortletRequest(resourceRequest);

		HttpServletRequest httpServletRequest =
			_portal.getOriginalServletRequest(
				_portal.getHttpServletRequest(liferayPortletRequest));

		String keywords = ParamUtil.getString(httpServletRequest, "keywords");

		if (!themeDisplay.isSignedIn() || Validator.isBlank(keywords)) {
			JSONPortletResponseUtil.writeJSON(
				resourceRequest, resourceResponse,
				_toJSONArray(Collections.emptyList()));

			return;
		}

		List<OmniSearchResult> omniSearchResults = new ArrayList<>();

		LiferayPortletResponse liferayPortletResponse =
			_portal.getLiferayPortletResponse(resourceResponse);

		ServiceTrackerList<OmniSearchResultProvider> serviceTrackerList =
			_serviceTrackerList;

		if (ParamUtil.getBoolean(httpServletRequest, "async")) {
			serviceTrackerList = _asyncServiceTrackerList;
		}

		for (OmniSearchResultProvider omniSearchResultProvider :
				serviceTrackerList) {

			try {
				omniSearchResults.addAll(
					omniSearchResultProvider.getOmniSearchResults(
						keywords, liferayPortletRequest, liferayPortletResponse,
						themeDisplay));
			}
			catch (Exception exception) {
				_log.error(
					"Unable to get results from omni search provider",
					exception);
			}
		}

		JSONPortletResponseUtil.writeJSON(
			resourceRequest, resourceResponse, _toJSONArray(omniSearchResults));
	}

	private ServiceTrackerList<OmniSearchResultProvider>
		_openServiceTrackerList(
			BundleContext bundleContext, String filterString) {

		return ServiceTrackerListFactory.open(
			bundleContext, OmniSearchResultProvider.class, filterString,
			Collections.reverseOrder(
				new PropertyServiceReferenceComparator<>(
					"omni.search.result.provider.order")));
	}

	private JSONArray _toJSONArray(List<OmniSearchResult> omniSearchResults)
		throws Exception {

		return JSONUtil.toJSONArray(
			omniSearchResults,
			omniSearchResult -> JSONUtil.put(
				"description", omniSearchResult.getDescription()
			).put(
				"icon", omniSearchResult.getIcon()
			).put(
				"omniSearchResults",
				_toJSONArray(omniSearchResult.getOmniSearchResults())
			).put(
				"title", omniSearchResult.getTitle()
			).put(
				"type", String.valueOf(omniSearchResult.getType())
			).put(
				"url", omniSearchResult.getURL()
			));
	}

	private static final String _ASYNC_FILTER_STRING =
		"(omni.search.result.provider.async=true)";

	private static final Log _log = LogFactoryUtil.getLog(
		OmniSearchResultsMVCResourceCommand.class);

	private ServiceTrackerList<OmniSearchResultProvider>
		_asyncServiceTrackerList;

	@Reference
	private Portal _portal;

	private ServiceTrackerList<OmniSearchResultProvider> _serviceTrackerList;

}