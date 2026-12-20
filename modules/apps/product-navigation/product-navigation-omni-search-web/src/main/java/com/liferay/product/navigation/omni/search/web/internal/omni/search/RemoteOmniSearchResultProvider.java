/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.product.navigation.omni.search.web.internal.omni.search;

import com.liferay.petra.executor.PortalExecutorManager;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.configuration.metatype.bnd.util.ConfigurableUtil;
import com.liferay.portal.kernel.cache.PortalCache;
import com.liferay.portal.kernel.cache.SingleVMPool;
import com.liferay.portal.kernel.json.JSONArray;
import com.liferay.portal.kernel.json.JSONFactory;
import com.liferay.portal.kernel.json.JSONObject;
import com.liferay.portal.kernel.log.Log;
import com.liferay.portal.kernel.log.LogFactoryUtil;
import com.liferay.portal.kernel.model.CompanyConstants;
import com.liferay.portal.kernel.portlet.LiferayPortletRequest;
import com.liferay.portal.kernel.portlet.LiferayPortletResponse;
import com.liferay.portal.kernel.servlet.HttpHeaders;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.ContentTypes;
import com.liferay.portal.kernel.util.GetterUtil;
import com.liferay.portal.kernel.util.Http;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.kernel.util.URLCodec;
import com.liferay.portal.kernel.util.Validator;
import com.liferay.product.navigation.omni.search.OmniSearchResult;
import com.liferay.product.navigation.omni.search.OmniSearchResultProvider;
import com.liferay.product.navigation.omni.search.constants.OmniSearchConstants;
import com.liferay.product.navigation.omni.search.web.internal.configuration.RemoteOmniSearchSourceConfiguration;

import java.net.HttpURLConnection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Dictionary;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.osgi.framework.Constants;
import org.osgi.service.cm.ManagedServiceFactory;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Reference;

/**
 * Searches every JSON API that an administrator adds as a remote source in
 * Instance Settings, all at once, so a slow source never delays the others.
 *
 * @author Marcos Castro
 */
@Component(
	property = {
		Constants.SERVICE_PID + "=com.liferay.product.navigation.omni.search.web.internal.configuration.RemoteOmniSearchSourceConfiguration",
		Constants.SERVICE_PID + "=com.liferay.product.navigation.omni.search.web.internal.configuration.RemoteOmniSearchSourceConfiguration.scoped",
		"omni.search.result.provider.async=true",
		"omni.search.result.provider.order:Integer=400"
	},
	service = {ManagedServiceFactory.class, OmniSearchResultProvider.class}
)
public class RemoteOmniSearchResultProvider
	implements ManagedServiceFactory, OmniSearchResultProvider {

	@Override
	public void deleted(String pid) {
		_remoteOmniSearchSources.remove(pid);
	}

	@Override
	public String getName() {
		return RemoteOmniSearchSourceConfiguration.class.getName();
	}

	@Override
	public List<OmniSearchResult> getOmniSearchResults(
		String keywords, LiferayPortletRequest liferayPortletRequest,
		LiferayPortletResponse liferayPortletResponse,
		ThemeDisplay themeDisplay) {

		List<RemoteOmniSearchSourceConfiguration>
			remoteOmniSearchSourceConfigurations = new ArrayList<>();

		for (RemoteOmniSearchSource remoteOmniSearchSource :
				_remoteOmniSearchSources.values()) {

			if ((remoteOmniSearchSource._companyId !=
					CompanyConstants.SYSTEM) &&
				(remoteOmniSearchSource._companyId !=
					themeDisplay.getCompanyId())) {

				continue;
			}

			remoteOmniSearchSourceConfigurations.add(
				remoteOmniSearchSource._remoteOmniSearchSourceConfiguration);
		}

		if (remoteOmniSearchSourceConfigurations.isEmpty()) {
			return new ArrayList<>();
		}

		remoteOmniSearchSourceConfigurations.sort(
			Comparator.comparingInt(
				RemoteOmniSearchSourceConfiguration::priority
			).reversed(
			).thenComparing(
				RemoteOmniSearchSourceConfiguration::name
			));

		ExecutorService executorService =
			_portalExecutorManager.getPortalExecutor(
				RemoteOmniSearchResultProvider.class.getName());

		List<Future<OmniSearchResult>> futures = new ArrayList<>();
		Locale locale = themeDisplay.getLocale();
		int timeout = 0;

		for (RemoteOmniSearchSourceConfiguration
				remoteOmniSearchSourceConfiguration :
					remoteOmniSearchSourceConfigurations) {

			futures.add(
				executorService.submit(
					() -> _getOmniSearchResult(
						remoteOmniSearchSourceConfiguration, keywords,
						locale)));

			timeout = Math.max(
				timeout, remoteOmniSearchSourceConfiguration.timeout());
		}

		long deadline = System.currentTimeMillis() + timeout + _TIMEOUT_MARGIN;
		List<OmniSearchResult> omniSearchResults = new ArrayList<>();

		for (Future<OmniSearchResult> future : futures) {
			try {
				OmniSearchResult omniSearchResult = future.get(
					Math.max(0, deadline - System.currentTimeMillis()),
					TimeUnit.MILLISECONDS);

				if (omniSearchResult != null) {
					omniSearchResults.add(omniSearchResult);
				}
			}
			catch (Exception exception) {
				future.cancel(true);

				if (_log.isDebugEnabled()) {
					_log.debug(exception);
				}
			}
		}

		return omniSearchResults;
	}

	@Override
	public void updated(String pid, Dictionary<String, ?> dictionary) {
		_remoteOmniSearchSources.put(
			pid,
			new RemoteOmniSearchSource(
				GetterUtil.getLong(
					dictionary.get("companyId"), CompanyConstants.SYSTEM),
				ConfigurableUtil.createConfigurable(
					RemoteOmniSearchSourceConfiguration.class, dictionary)));
	}

	@Activate
	protected void activate() {
		_portalCache =
			(PortalCache<String, String>)_singleVMPool.getPortalCache(
				RemoteOmniSearchResultProvider.class.getName());
	}

	@Deactivate
	protected void deactivate() {
		_singleVMPool.removePortalCache(
			RemoteOmniSearchResultProvider.class.getName());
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

	private String _getIcon(String icon) {
		if (Validator.isNull(icon)) {
			return _DEFAULT_ICON;
		}

		// An icon is either the name of a Clay icon or an image. Images are
		// limited to HTTPS and data URLs because the browser loads them.

		if (!icon.contains(StringPool.COLON) ||
			StringUtil.startsWith(icon, "data:image/") ||
			StringUtil.startsWith(icon, "https://")) {

			return icon;
		}

		return _DEFAULT_ICON;
	}

	private JSONObject _getJSONObject(
		String location, Locale locale, int timeout) {

		String cacheKey = location + StringPool.POUND + locale;

		String json = _portalCache.get(cacheKey);

		if (json == null) {
			json = _fetch(location, locale, timeout);

			if (json == null) {
				return null;
			}

			_portalCache.put(cacheKey, json, _SUCCESS_TTL);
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

	private OmniSearchResult _getOmniSearchResult(
		RemoteOmniSearchSourceConfiguration remoteOmniSearchSourceConfiguration,
		String keywords, Locale locale) {

		String searchURL = remoteOmniSearchSourceConfiguration.searchURL();

		Long time = _unavailableTimes.get(searchURL);

		if ((time != null) && (time > System.currentTimeMillis())) {
			return null;
		}

		JSONObject jsonObject = _getJSONObject(
			StringUtil.replace(
				searchURL, "{keywords}",
				URLCodec.encodeURL(keywords.trim(), true)),
			locale, remoteOmniSearchSourceConfiguration.timeout());

		if (jsonObject == null) {

			// Skip an unavailable source for a while so that it does not add
			// its timeout to every search

			_unavailableTimes.put(
				searchURL, System.currentTimeMillis() + _UNAVAILABLE_TIME);

			return null;
		}

		Object items = _getValue(
			jsonObject, remoteOmniSearchSourceConfiguration.itemsPath());

		if (!(items instanceof JSONArray)) {
			return null;
		}

		JSONArray itemsJSONArray = (JSONArray)items;

		String description = remoteOmniSearchSourceConfiguration.description();

		if (Validator.isNull(description)) {
			description = remoteOmniSearchSourceConfiguration.name();
		}

		String icon = _getIcon(remoteOmniSearchSourceConfiguration.icon());
		List<OmniSearchResult> omniSearchResults = new ArrayList<>();

		for (int i = 0;
			 (i < itemsJSONArray.length()) &&
			 (omniSearchResults.size() <
				 OmniSearchConstants.MAX_ENTRIES_PER_SECTION);
			 i++) {

			JSONObject itemJSONObject = itemsJSONArray.getJSONObject(i);

			if (itemJSONObject == null) {
				continue;
			}

			String title = _getString(
				itemJSONObject, locale,
				remoteOmniSearchSourceConfiguration.titlePath());
			String url = _getURL(
				itemJSONObject, locale,
				remoteOmniSearchSourceConfiguration.urlTemplate());

			if (Validator.isNull(title) || (url == null)) {
				continue;
			}

			omniSearchResults.add(
				new OmniSearchResult(description, icon, title, url));
		}

		if (omniSearchResults.isEmpty()) {
			return null;
		}

		int totalCount = GetterUtil.getInteger(
			_getValue(
				jsonObject,
				remoteOmniSearchSourceConfiguration.totalCountPath()),
			itemsJSONArray.length());

		return new OmniSearchResult(
			icon, omniSearchResults,
			StringBundler.concat(
				remoteOmniSearchSourceConfiguration.name(), " (", totalCount,
				")"));
	}

	private String _getString(
		JSONObject jsonObject, Locale locale, String path) {

		Object value = _getValue(jsonObject, path);

		if (value == null) {
			return null;
		}

		if (!(value instanceof JSONObject)) {
			return String.valueOf(value);
		}

		// Localized maps such as {"en_US": "...", "es_ES": "..."} resolve to
		// the user's language, or to the first language available

		JSONObject localizedJSONObject = (JSONObject)value;

		String string = localizedJSONObject.getString(
			LocaleUtil.toLanguageId(locale));

		if (Validator.isNotNull(string)) {
			return string;
		}

		Iterator<String> iterator = localizedJSONObject.keys();

		if (iterator.hasNext()) {
			return localizedJSONObject.getString(iterator.next());
		}

		return null;
	}

	private String _getURL(
		JSONObject jsonObject, Locale locale, String urlTemplate) {

		Matcher matcher = _placeholderPattern.matcher(urlTemplate);
		StringBuilder sb = new StringBuilder();

		while (matcher.find()) {
			String value = _getString(jsonObject, locale, matcher.group(1));

			if (Validator.isNull(value)) {
				return null;
			}

			matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
		}

		matcher.appendTail(sb);

		String url = sb.toString();

		if (!StringUtil.startsWith(url, "http://") &&
			!StringUtil.startsWith(url, "https://")) {

			return null;
		}

		return url;
	}

	private Object _getValue(JSONObject jsonObject, String path) {
		if (Validator.isNull(path)) {
			return null;
		}

		Object value = jsonObject;

		for (String key : StringUtil.split(path, StringPool.PERIOD)) {
			if (!(value instanceof JSONObject)) {
				return null;
			}

			JSONObject valueJSONObject = (JSONObject)value;

			value = valueJSONObject.get(key);
		}

		return value;
	}

	private static final String _DEFAULT_ICON = "globe";

	private static final int _SUCCESS_TTL = 300;

	private static final int _TIMEOUT_MARGIN = 500;

	private static final long _UNAVAILABLE_TIME = 60000;

	private static final Log _log = LogFactoryUtil.getLog(
		RemoteOmniSearchResultProvider.class);

	private static final Pattern _placeholderPattern = Pattern.compile(
		"\\{([^}]+)\\}");

	@Reference
	private Http _http;

	@Reference
	private JSONFactory _jsonFactory;

	private PortalCache<String, String> _portalCache;

	@Reference
	private PortalExecutorManager _portalExecutorManager;

	private final Map<String, RemoteOmniSearchSource> _remoteOmniSearchSources =
		new ConcurrentHashMap<>();

	@Reference
	private SingleVMPool _singleVMPool;

	private final Map<String, Long> _unavailableTimes =
		new ConcurrentHashMap<>();

	private static class RemoteOmniSearchSource {

		private RemoteOmniSearchSource(
			long companyId,
			RemoteOmniSearchSourceConfiguration
				remoteOmniSearchSourceConfiguration) {

			_companyId = companyId;
			_remoteOmniSearchSourceConfiguration =
				remoteOmniSearchSourceConfiguration;
		}

		private final long _companyId;
		private final RemoteOmniSearchSourceConfiguration
			_remoteOmniSearchSourceConfiguration;

	}

}