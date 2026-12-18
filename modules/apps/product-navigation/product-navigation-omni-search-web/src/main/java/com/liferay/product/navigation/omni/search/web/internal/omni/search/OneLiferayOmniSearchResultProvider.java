/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.product.navigation.omni.search.web.internal.omni.search;

import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.kernel.cache.PortalCache;
import com.liferay.portal.kernel.cache.SingleVMPool;
import com.liferay.portal.kernel.exception.PortalException;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.portlet.LiferayPortletRequest;
import com.liferay.portal.kernel.portlet.LiferayPortletResponse;
import com.liferay.portal.kernel.servlet.HttpHeaders;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.Http;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.URLCodec;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.product.navigation.omni.search.OmniSearchResult;
import com.liferay.product.navigation.omni.search.OmniSearchResultProvider;
import com.liferay.product.navigation.omni.search.constants.OmniSearchConstants;
import com.liferay.product.navigation.omni.search.web.internal.configuration.OneLiferayOmniSearchConfiguration;

import java.net.HttpURLConnection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;

/**
 * Searches the Marketplace catalog of One Liferay through its public
 * headless commerce API, so Omni Search can show results from a source other
 * than the current portal.
 *
 * @author Marcos Castro
 */
@Component(
	property = {
		"omni.search.result.provider.async=true",
		"omni.search.result.provider.order:Integer=400"
	},
	service = OmniSearchResultProvider.class
)
public class OneLiferayOmniSearchResultProvider
	implements OmniSearchResultProvider {

	@Override
	public List<OmniSearchResult> getOmniSearchResults(
			String keywords, LiferayPortletRequest liferayPortletRequest,
			LiferayPortletResponse liferayPortletResponse,
			ThemeDisplay themeDisplay)
		throws PortalException {

		OneLiferayOmniSearchConfiguration oneLiferayOmniSearchConfiguration =
			_configurationProvider.getCompanyConfiguration(
				OneLiferayOmniSearchConfiguration.class,
				themeDisplay.getCompanyId());

		if (!oneLiferayOmniSearchConfiguration.enabled()) {
			return Collections.emptyList();
		}

		String url = oneLiferayOmniSearchConfiguration.url();

		if (url.endsWith(StringPool.SLASH)) {
			url = url.substring(0, url.length() - 1);
		}

		String channelId = _getChannelId(
			oneLiferayOmniSearchConfiguration, themeDisplay.getLocale(), url);

		if (channelId == null) {
			return Collections.emptyList();
		}

		JSONObject jsonObject = _getJSONObject(
			StringBundler.concat(
				url, _CATALOG_PATH, "/channels/", channelId,
				"/products?fields=name,urls&pageSize=",
				OmniSearchConstants.MAX_ENTRIES_PER_SECTION, "&search=",
				URLCodec.encodeURL(keywords.trim(), true)),
			themeDisplay.getLocale(),
			oneLiferayOmniSearchConfiguration.timeout());

		if (jsonObject == null) {
			return Collections.emptyList();
		}

		JSONArray itemsJSONArray = jsonObject.getJSONArray("items");

		if (itemsJSONArray == null) {
			return Collections.emptyList();
		}

		String description = StringBundler.concat(
			_ONE_LIFERAY, " › ",
			LanguageUtil.get(themeDisplay.getLocale(), "marketplace"));
		List<OmniSearchResult> omniSearchResults = new ArrayList<>();

		for (int i = 0; i < itemsJSONArray.length(); i++) {
			JSONObject itemJSONObject = itemsJSONArray.getJSONObject(i);

			String slug = _getSlug(
				itemJSONObject.getJSONObject("urls"), themeDisplay.getLocale());

			if (Validator.isNull(slug)) {
				continue;
			}

			omniSearchResults.add(
				new OmniSearchResult(
					description, "marketplace",
					itemJSONObject.getString("name"),
					StringBundler.concat(url, "/p/", slug)));
		}

		if (omniSearchResults.isEmpty()) {
			return Collections.emptyList();
		}

		return Collections.singletonList(
			new OmniSearchResult(
				"marketplace", omniSearchResults,
				StringBundler.concat(
					_ONE_LIFERAY, " (", jsonObject.getInt("totalCount"), ")")));
	}

	@Activate
	protected void activate() {
		_portalCache =
			(PortalCache<String, String>)_singleVMPool.getPortalCache(
				OneLiferayOmniSearchResultProvider.class.getName());
	}

	@Deactivate
	protected void deactivate() {
		_singleVMPool.removePortalCache(
			OneLiferayOmniSearchResultProvider.class.getName());
	}

	private String _fetch(String location, Locale locale, int timeout) {
		Http.Options options = new Http.Options();

		options.addHeader(HttpHeaders.ACCEPT, ContentTypes.APPLICATION_JSON);
		options.addHeader(
			"Accept-Language", LocaleUtil.toBCP47LanguageId(locale));
		options.setLocation(location);
		options.setTimeout(timeout);

		try {
			String json = _http.URLtoString(options);

			Http.Response response = options.getResponse();

			if (response.getResponseCode() == HttpURLConnection.HTTP_OK) {
				return json;
			}

			if (_log.isWarnEnabled()) {
				_log.warn(
					StringBundler.concat(
						"Unexpected response code ", response.getResponseCode(),
						" from ", location));
			}
		}
		catch (Exception exception) {
			if (_log.isWarnEnabled()) {
				_log.warn("Unable to reach " + location, exception);
			}
		}

		return null;
	}

	private String _getChannelId(
		OneLiferayOmniSearchConfiguration oneLiferayOmniSearchConfiguration,
		Locale locale, String url) {

		JSONObject jsonObject = _getJSONObject(
			url + _CATALOG_PATH + "/channels?pageSize=100", locale,
			oneLiferayOmniSearchConfiguration.timeout());

		if (jsonObject == null) {
			return null;
		}

		JSONArray itemsJSONArray = jsonObject.getJSONArray("items");

		if (itemsJSONArray == null) {
			return null;
		}

		for (int i = 0; i < itemsJSONArray.length(); i++) {
			JSONObject itemJSONObject = itemsJSONArray.getJSONObject(i);

			if (StringUtil.equals(
					itemJSONObject.getString("externalReferenceCode"),
					oneLiferayOmniSearchConfiguration.
						channelExternalReferenceCode())) {

				return itemJSONObject.getString("id");
			}
		}

		return null;
	}

	private JSONObject _getJSONObject(
		String location, Locale locale, int timeout) {

		String cacheKey = location + StringPool.POUND + locale;

		String json = _portalCache.get(cacheKey);

		if (json == null) {
			json = _fetch(location, locale, timeout);

			if (json == null) {

				// Remember the failure briefly so an unavailable source does
				// not add its timeout to every keystroke

				_portalCache.put(cacheKey, StringPool.BLANK, _FAILURE_TTL);

				return null;
			}

			_portalCache.put(cacheKey, json, _SUCCESS_TTL);
		}

		if (json.isEmpty()) {
			return null;
		}

		try {
			return _jsonFactory.createJSONObject(json);
		}
		catch (Exception exception) {
			if (_log.isDebugEnabled()) {
				_log.debug(
					"Unable to parse response from " + location, exception);
			}

			return null;
		}
	}

	private String _getSlug(JSONObject urlsJSONObject, Locale locale) {
		if (urlsJSONObject == null) {
			return null;
		}

		String slug = urlsJSONObject.getString(LocaleUtil.toLanguageId(locale));

		if (Validator.isNotNull(slug)) {
			return slug;
		}

		Iterator<String> iterator = urlsJSONObject.keys();

		if (iterator.hasNext()) {
			return urlsJSONObject.getString(iterator.next());
		}

		return null;
	}

	private static final String _CATALOG_PATH =
		"/o/headless-commerce-delivery-catalog/v1.0";

	private static final int _FAILURE_TTL = 60;

	private static final String _ONE_LIFERAY = "One Liferay";

	private static final int _SUCCESS_TTL = 300;

	private static final Log _log = LogFactoryUtil.getLog(
		OneLiferayOmniSearchResultProvider.class);

	@Reference
	private ConfigurationProvider _configurationProvider;

	@Reference
	private Http _http;

	@Reference
	private JSONFactory _jsonFactory;

	private PortalCache<String, String> _portalCache;

	@Reference
	private SingleVMPool _singleVMPool;

}