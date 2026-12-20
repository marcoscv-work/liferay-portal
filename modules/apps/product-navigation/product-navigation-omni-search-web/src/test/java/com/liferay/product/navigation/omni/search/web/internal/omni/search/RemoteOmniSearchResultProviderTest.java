/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.product.navigation.omni.search.web.internal.omni.search;

import com.liferay.petra.concurrent.DefaultNoticeableFuture;
import com.liferay.petra.concurrent.NoticeableExecutorService;
import com.liferay.petra.executor.PortalExecutorManager;
import com.liferay.portal.json.JSONFactoryImpl;
import com.liferay.portal.kernel.cache.PortalCache;
import com.liferay.portal.kernel.cache.SingleVMPool;
import com.liferay.portal.kernel.test.ReflectionTestUtil;
import com.liferay.portal.kernel.theme.ThemeDisplay;
import com.liferay.portal.kernel.util.HashMapDictionaryBuilder;
import com.liferay.portal.kernel.util.Http;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.test.rule.LiferayUnitTestRule;
import com.liferay.product.navigation.omni.search.OmniSearchResult;

import java.io.IOException;

import java.net.HttpURLConnection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;

import org.junit.Assert;
import org.junit.Before;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;

import org.mockito.Mockito;

/**
 * @author Marcos Castro
 */
public class RemoteOmniSearchResultProviderTest {

	@ClassRule
	@Rule
	public static final LiferayUnitTestRule liferayUnitTestRule =
		LiferayUnitTestRule.INSTANCE;

	@Before
	public void setUp() throws Exception {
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

		NoticeableExecutorService noticeableExecutorService = Mockito.mock(
			NoticeableExecutorService.class);

		Mockito.when(
			noticeableExecutorService.submit(Mockito.any(Callable.class))
		).thenAnswer(
			invocationOnMock -> {
				DefaultNoticeableFuture<Object> defaultNoticeableFuture =
					new DefaultNoticeableFuture<>(
						invocationOnMock.getArgument(0));

				defaultNoticeableFuture.run();

				return defaultNoticeableFuture;
			}
		);

		PortalExecutorManager portalExecutorManager = Mockito.mock(
			PortalExecutorManager.class);

		Mockito.when(
			portalExecutorManager.getPortalExecutor(Mockito.anyString())
		).thenReturn(
			noticeableExecutorService
		);

		Mockito.when(
			_themeDisplay.getCompanyId()
		).thenReturn(
			_COMPANY_ID
		);

		Mockito.when(
			_themeDisplay.getLocale()
		).thenReturn(
			LocaleUtil.SPAIN
		);

		ReflectionTestUtil.setFieldValue(
			_remoteOmniSearchResultProvider, "_http", _http);
		ReflectionTestUtil.setFieldValue(
			_remoteOmniSearchResultProvider, "_jsonFactory",
			new JSONFactoryImpl());
		ReflectionTestUtil.setFieldValue(
			_remoteOmniSearchResultProvider, "_portalExecutorManager",
			portalExecutorManager);
		ReflectionTestUtil.setFieldValue(
			_remoteOmniSearchResultProvider, "_singleVMPool", _singleVMPool);

		_remoteOmniSearchResultProvider.activate();
	}

	@Test
	public void testGetOmniSearchResults() throws Exception {
		_addRemoteOmniSearchSource(
			_COMPANY_ID, "One Liferay",
			"https://one.liferay.com/products?search={keywords}",
			"https://one.liferay.com/p/{urls}");

		_setUpHttp(
			"{\"items\": [{\"name\": \"AI Hub\", \"urls\": {\"en_US\": " +
				"\"ai-hub\", \"es_ES\": \"ai-hub-es\"}}, {\"name\": \"No " +
					"URL\"}], \"totalCount\": 30}");

		List<OmniSearchResult> omniSearchResults =
			_remoteOmniSearchResultProvider.getOmniSearchResults(
				"ai hub", null, null, _themeDisplay);

		OmniSearchResult sectionOmniSearchResult = omniSearchResults.get(0);

		Assert.assertEquals(
			"One Liferay (30)", sectionOmniSearchResult.getTitle());

		List<OmniSearchResult> entryOmniSearchResults =
			sectionOmniSearchResult.getOmniSearchResults();

		OmniSearchResult entryOmniSearchResult = entryOmniSearchResults.get(0);

		Assert.assertEquals(
			"One Liferay", entryOmniSearchResult.getDescription());
		Assert.assertEquals("AI Hub", entryOmniSearchResult.getTitle());
		Assert.assertEquals(
			"https://one.liferay.com/p/ai-hub-es",
			entryOmniSearchResult.getURL());

		Assert.assertEquals(
			entryOmniSearchResults.toString(), 1,
			entryOmniSearchResults.size());
		Assert.assertEquals(
			omniSearchResults.toString(), 1, omniSearchResults.size());

		Mockito.verify(
			_http
		).URLtoString(
			Mockito.argThat(
				(Http.Options options) -> Objects.equals(
					options.getLocation(),
					"https://one.liferay.com/products?search=ai%20hub"))
		);
	}

	@Test
	public void testGetOmniSearchResultsWhenIconIsImage() throws Exception {
		String[][] icons = {
			{"data:image/svg+xml,<svg/>", "data:image/svg+xml,<svg/>"},
			{"https://example.com/icon.svg", "https://example.com/icon.svg"},
			{"javascript:alert(1)", "globe"}
		};

		_setUpHttp("{\"items\": [{\"id\": 1, \"name\": \"Result\"}]}");

		for (String[] icon : icons) {
			_remoteOmniSearchResultProvider.updated(
				"source",
				HashMapDictionaryBuilder.<String, Object>put(
					"companyId", _COMPANY_ID
				).put(
					"icon", icon[0]
				).put(
					"name", "Source"
				).put(
					"searchURL", "https://example.com/search?q={keywords}"
				).put(
					"urlTemplate", "https://example.com/{id}"
				).build());

			List<OmniSearchResult> omniSearchResults =
				_remoteOmniSearchResultProvider.getOmniSearchResults(
					"ai hub", null, null, _themeDisplay);

			OmniSearchResult omniSearchResult = omniSearchResults.get(0);

			Assert.assertEquals(icon[1], omniSearchResult.getIcon());
		}
	}

	@Test
	public void testGetOmniSearchResultsWhenPriorityIsSet() throws Exception {
		Object[][] sources = {{"Alpha", 0}, {"Beta", 10}, {"Gamma", 10}};

		for (Object[] source : sources) {
			_remoteOmniSearchResultProvider.updated(
				(String)source[0],
				HashMapDictionaryBuilder.<String, Object>put(
					"companyId", _COMPANY_ID
				).put(
					"name", source[0]
				).put(
					"priority", source[1]
				).put(
					"searchURL", "https://example.com/search?q={keywords}"
				).put(
					"urlTemplate", "https://example.com/{id}"
				).build());
		}

		_setUpHttp("{\"items\": [{\"id\": 1, \"name\": \"Result\"}]}");

		List<String> titles = new ArrayList<>();

		for (OmniSearchResult omniSearchResult :
				_remoteOmniSearchResultProvider.getOmniSearchResults(
					"ai hub", null, null, _themeDisplay)) {

			titles.add(omniSearchResult.getTitle());
		}

		Assert.assertEquals(
			Arrays.asList("Beta (1)", "Gamma (1)", "Alpha (1)"), titles);
	}

	@Test
	public void testGetOmniSearchResultsWhenResultURLIsNotHTTP()
		throws Exception {

		_addRemoteOmniSearchSource(
			_COMPANY_ID, "Other", "https://other.com/search?q={keywords}",
			"{url}");

		_setUpHttp(
			"{\"items\": [{\"name\": \"Script\", \"url\": " +
				"\"javascript:alert(1)\"}]}");

		Assert.assertTrue(
			_remoteOmniSearchResultProvider.getOmniSearchResults(
				"ai hub", null, null, _themeDisplay
			).isEmpty());
	}

	@Test
	public void testGetOmniSearchResultsWhenSourceBelongsToAnotherCompany()
		throws Exception {

		_addRemoteOmniSearchSource(
			_COMPANY_ID + 1, "Other", "https://other.com/search?q={keywords}",
			"https://other.com/{id}");

		Assert.assertTrue(
			_remoteOmniSearchResultProvider.getOmniSearchResults(
				"ai hub", null, null, _themeDisplay
			).isEmpty());

		Mockito.verifyNoInteractions(_http);
	}

	@Test
	public void testGetOmniSearchResultsWhenSourceIsUnavailable()
		throws Exception {

		_addRemoteOmniSearchSource(
			0, "Down", "https://down.com/search?q={keywords}",
			"https://down.com/{id}");
		_addRemoteOmniSearchSource(
			_COMPANY_ID, "Up", "https://up.com/search?q={keywords}",
			"https://up.com/{id}");

		Mockito.when(
			_http.URLtoString(Mockito.any(Http.Options.class))
		).thenAnswer(
			invocationOnMock -> {
				Http.Options options = invocationOnMock.getArgument(0);

				String location = options.getLocation();

				if (location.startsWith("https://down.com")) {
					throw new IOException();
				}

				Http.Response response = options.getResponse();

				response.setResponseCode(HttpURLConnection.HTTP_OK);

				return "{\"items\": [{\"id\": 1, \"name\": \"Up result\"}]}";
			}
		);

		for (String keywords : new String[] {"ai hub", "kanban"}) {
			List<OmniSearchResult> omniSearchResults =
				_remoteOmniSearchResultProvider.getOmniSearchResults(
					keywords, null, null, _themeDisplay);

			OmniSearchResult omniSearchResult = omniSearchResults.get(0);

			Assert.assertEquals("Up (1)", omniSearchResult.getTitle());

			Assert.assertEquals(
				omniSearchResults.toString(), 1, omniSearchResults.size());
		}

		Mockito.verify(
			_http, Mockito.times(3)
		).URLtoString(
			Mockito.any(Http.Options.class)
		);
	}

	private void _addRemoteOmniSearchSource(
		long companyId, String name, String searchURL, String urlTemplate) {

		_remoteOmniSearchResultProvider.updated(
			name,
			HashMapDictionaryBuilder.<String, Object>put(
				"companyId", companyId
			).put(
				"name", name
			).put(
				"searchURL", searchURL
			).put(
				"urlTemplate", urlTemplate
			).build());
	}

	private void _setUpHttp(String json) throws Exception {
		Mockito.when(
			_http.URLtoString(Mockito.any(Http.Options.class))
		).thenAnswer(
			invocationOnMock -> {
				Http.Options options = invocationOnMock.getArgument(0);

				Http.Response response = options.getResponse();

				response.setResponseCode(HttpURLConnection.HTTP_OK);

				return json;
			}
		);
	}

	private static final long _COMPANY_ID = 20096;

	private final Http _http = Mockito.mock(Http.class);
	private final PortalCache<String, String> _portalCache = Mockito.mock(
		PortalCache.class);
	private final RemoteOmniSearchResultProvider
		_remoteOmniSearchResultProvider = new RemoteOmniSearchResultProvider();
	private final SingleVMPool _singleVMPool = Mockito.mock(SingleVMPool.class);
	private final ThemeDisplay _themeDisplay = Mockito.mock(ThemeDisplay.class);

}