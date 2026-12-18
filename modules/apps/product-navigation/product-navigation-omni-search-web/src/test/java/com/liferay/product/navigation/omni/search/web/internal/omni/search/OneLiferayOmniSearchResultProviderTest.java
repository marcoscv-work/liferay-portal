/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.product.navigation.omni.search.web.internal.omni.search;

import com.liferay.portal.configuration.module.configuration.ConfigurationProvider;
import com.liferay.portal.json.JSONFactoryImpl;
import com.liferay.portal.kernel.cache.PortalCache;
import com.liferay.portal.kernel.cache.SingleVMPool;
import com.liferay.portal.kernel.language.Language;
import com.liferay.portal.kernel.language.LanguageUtil;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.Http;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;
import com.liferay.product.navigation.omni.search.OmniSearchResult;
import com.liferay.product.navigation.omni.search.web.internal.configuration.OneLiferayOmniSearchConfiguration;

import java.io.IOException;

import java.net.HttpURLConnection;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Marcos Castro
 */
public class OneLiferayOmniSearchResultProviderTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() throws Exception {
		LanguageUtil languageUtil = new LanguageUtil();

		Language language = Mockito.mock(Language.class);

		Mockito.when(
			language.get(Mockito.any(Locale.class), Mockito.anyString())
		).thenAnswer(
			invocationOnMock -> invocationOnMock.getArgument(1)
		);

		languageUtil.setLanguage(language);

		Mockito.when(
			_configurationProvider.getCompanyConfiguration(
				OneLiferayOmniSearchConfiguration.class, _COMPANY_ID)
		).thenReturn(
			_oneLiferayOmniSearchConfiguration
		);

		Mockito.when(
			_oneLiferayOmniSearchConfiguration.channelExternalReferenceCode()
		).thenReturn(
			"LIFERAY_ONE_CHANNEL"
		);

		Mockito.when(
			_oneLiferayOmniSearchConfiguration.enabled()
		).thenReturn(
			true
		);

		Mockito.when(
			_oneLiferayOmniSearchConfiguration.timeout()
		).thenReturn(
			1500
		);

		Mockito.when(
			_oneLiferayOmniSearchConfiguration.url()
		).thenReturn(
			"https://one.liferay.com/"
		);

		Map<String, String> cache = new HashMap<>();

		Mockito.when(
			_portalCache.get(Mockito.anyString())
		).thenAnswer(
			invocationOnMock -> cache.get(invocationOnMock.getArgument(0))
		);

		Mockito.doAnswer(
			invocationOnMock -> cache.put(
				invocationOnMock.getArgument(0),
				invocationOnMock.getArgument(1))
		).when(
			_portalCache
		).put(
			Mockito.anyString(), Mockito.anyString(), Mockito.anyInt()
		);

		Mockito.doReturn(
			_portalCache
		).when(
			_singleVMPool
		).getPortalCache(
			Mockito.anyString()
		);

		Mockito.when(
			_themeDisplay.getCompanyId()
		).thenReturn(
			_COMPANY_ID
		);

		Mockito.when(
			_themeDisplay.getLocale()
		).thenReturn(
			LocaleUtil.US
		);

		ReflectionTestUtil.setFieldValue(
			_oneLiferayOmniSearchResultProvider, "_configurationProvider",
			_configurationProvider);
		ReflectionTestUtil.setFieldValue(
			_oneLiferayOmniSearchResultProvider, "_http", _http);
		ReflectionTestUtil.setFieldValue(
			_oneLiferayOmniSearchResultProvider, "_jsonFactory",
			new JSONFactoryImpl());
		ReflectionTestUtil.setFieldValue(
			_oneLiferayOmniSearchResultProvider, "_singleVMPool",
			_singleVMPool);

		_oneLiferayOmniSearchResultProvider.activate();
	}

	@Test
	public void testGetOmniSearchResults() throws Exception {
		_setUpHttp(
			"{\"items\": [{\"externalReferenceCode\": " +
				"\"LIFERAY_ONE_CHANNEL\", \"id\": 123}]}",
			"{\"items\": [{\"name\": \"AI Hub\", \"urls\": {\"en_US\": " +
				"\"ai-hub\"}}, {\"name\": \"No URL\"}], \"totalCount\": 30}");

		List<OmniSearchResult> omniSearchResults =
			_oneLiferayOmniSearchResultProvider.getOmniSearchResults(
				"ai hub", null, null, _themeDisplay);

		OmniSearchResult sectionOmniSearchResult = omniSearchResults.get(0);

		Assert.assertEquals(
			"One Liferay (30)", sectionOmniSearchResult.getTitle());

		List<OmniSearchResult> entryOmniSearchResults =
			sectionOmniSearchResult.getOmniSearchResults();

		OmniSearchResult entryOmniSearchResult = entryOmniSearchResults.get(0);

		Assert.assertEquals(
			"One Liferay › marketplace",
			entryOmniSearchResult.getDescription());
		Assert.assertEquals("AI Hub", entryOmniSearchResult.getTitle());
		Assert.assertEquals(
			"https://one.liferay.com/p/ai-hub", entryOmniSearchResult.getURL());

		Assert.assertEquals(
			entryOmniSearchResults.toString(), 1,
			entryOmniSearchResults.size());
		Assert.assertEquals(
			omniSearchResults.toString(), 1, omniSearchResults.size());
	}

	@Test
	public void testGetOmniSearchResultsWhenChannelIsMissing()
		throws Exception {

		_setUpHttp("{\"items\": []}", "{\"items\": []}");

		Assert.assertTrue(
			_oneLiferayOmniSearchResultProvider.getOmniSearchResults(
				"ai hub", null, null, _themeDisplay
			).isEmpty());
	}

	@Test
	public void testGetOmniSearchResultsWhenDisabled() throws Exception {
		Mockito.when(
			_oneLiferayOmniSearchConfiguration.enabled()
		).thenReturn(
			false
		);

		Assert.assertTrue(
			_oneLiferayOmniSearchResultProvider.getOmniSearchResults(
				"ai hub", null, null, _themeDisplay
			).isEmpty());

		Mockito.verifyNoInteractions(_http);
	}

	@Test
	public void testGetOmniSearchResultsWhenSourceIsUnavailable()
		throws Exception {

		Mockito.when(
			_http.URLtoString(Mockito.any(Http.Options.class))
		).thenThrow(
			new IOException()
		);

		for (int i = 0; i < 2; i++) {
			Assert.assertTrue(
				_oneLiferayOmniSearchResultProvider.getOmniSearchResults(
					"ai hub", null, null, _themeDisplay
				).isEmpty());
		}

		Mockito.verify(
			_http, Mockito.times(1)
		).URLtoString(
			Mockito.any(Http.Options.class)
		);
	}

	private void _setUpHttp(String channelsJSON, String productsJSON)
		throws Exception {

		Mockito.when(
			_http.URLtoString(Mockito.any(Http.Options.class))
		).thenAnswer(
			invocationOnMock -> {
				Http.Options options = invocationOnMock.getArgument(0);

				Http.Response response = options.getResponse();

				response.setResponseCode(HttpURLConnection.HTTP_OK);

				String location = options.getLocation();

				if (location.contains("/products?")) {
					return productsJSON;
				}

				return channelsJSON;
			}
		);
	}

	private static final long _COMPANY_ID = 20096;

	private final ConfigurationProvider _configurationProvider = Mockito.mock(
		ConfigurationProvider.class);
	private final Http _http = Mockito.mock(Http.class);
	private final OneLiferayOmniSearchConfiguration
		_oneLiferayOmniSearchConfiguration = Mockito.mock(
			OneLiferayOmniSearchConfiguration.class);
	private final OneLiferayOmniSearchResultProvider
		_oneLiferayOmniSearchResultProvider =
			new OneLiferayOmniSearchResultProvider();
	private final PortalCache<String, String> _portalCache = Mockito.mock(
		PortalCache.class);
	private final SingleVMPool _singleVMPool = Mockito.mock(SingleVMPool.class);
	private final ThemeDisplay _themeDisplay = Mockito.mock(ThemeDisplay.class);

}