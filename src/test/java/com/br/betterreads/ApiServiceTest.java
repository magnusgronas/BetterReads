package com.br.betterreads;

import com.br.betterreads.model.Book;
import com.br.betterreads.model.OpenLibraryTrendingResponse;
import com.br.betterreads.service.ApiService;
import com.br.betterreads.util.BookMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

public class ApiServiceTest {

    private RestTemplate restTemplate;
    private ApiService apiService;
    private MockRestServiceServer mockServer;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        apiService = new ApiService(null, null, null, restTemplate);
        mockServer = MockRestServiceServer.createServer(restTemplate);
    }

    @Test
    void fetchTrendingBookShouldReturnCorrectBooks() {
        int limit = 10;
        String apiUrl = "https://openlibrary.org/trending/weekly.json?limit=" + limit;

        String mockJson = "{\"works\":[" +
                "{\"key\":\"/works/OL1234W\",\"title\":\"Test Book 1\",\"author_name\":[\"Author One\"],\"first_publish_year\":2020,\"cover_i\":12345}," +
                "{\"key\":\"/works/OL5678W\",\"title\":\"Test Book 2\",\"author_name\":[\"Author Two\"],\"first_publish_year\":2021,\"cover_i\":67890}" +
                "]}";

        mockServer.expect(requestTo(apiUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(mockJson, MediaType.APPLICATION_JSON));

        List<OpenLibraryTrendingResponse.TrendingBook> result = apiService.fetchTrendingBooks(limit);

        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals("Test Book 1", result.get(0).getTitle());
        assertEquals(12345, result.get(0).getCover_i());
        assertEquals("https://covers.openlibrary.org/b/id/12345-M.jpg", result.get(0).getCoverUrl());
        assertEquals("Test Book 2", result.get(1).getTitle());
        assertEquals("https://covers.openlibrary.org/b/id/67890-M.jpg", result.get(1).getCoverUrl());

        mockServer.verify();
    }

    @Test
    void fetchTrendingBooks_shouldGenerateCorrectCoverUrls() {
        int limit = 10;
        String apiUrl = "https://openlibrary.org/trending/weekly.json?limit=" + limit;

        String mockJson = "{\"works\":[" +
                "{\"key\":\"/works/OL1234W\",\"title\":\"Test Book 1\",\"author_name\":[\"Author One\"],\"first_publish_year\":2020,\"cover_i\":12345}," +
                "{\"key\":\"/works/OL5678W\",\"title\":\"Test Book 2\",\"author_name\":[\"Author Two\"],\"first_publish_year\":2021,\"cover_i\":67890}" +
                "]}";

        mockServer.expect(requestTo(apiUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(mockJson, MediaType.APPLICATION_JSON));

        List<OpenLibraryTrendingResponse.TrendingBook> result = apiService.fetchTrendingBooks(limit);

        assertEquals("https://covers.openlibrary.org/b/id/12345-M.jpg", result.get(0).getCoverUrl());
        assertEquals("https://covers.openlibrary.org/b/id/67890-M.jpg", result.get(1).getCoverUrl());

        System.out.println("Book: " + result.get(0).getTitle() +
                ", cover_i: " + result.get(0).getCover_i() +
                ", coverURL: " + result.get(0).getCoverUrl());

        mockServer.verify();
    }

    @Test
    void bookMapperShouldPreserveCoverUrls() {
        OpenLibraryTrendingResponse.TrendingBook trendingBook = new OpenLibraryTrendingResponse.TrendingBook();
        trendingBook.setTitle("Test Book");
        trendingBook.setAuthor_name(List.of("Test Author"));
        trendingBook.setCover_i(12345);

        BookMapper bookMapper = new BookMapper();

        Book convertedBook = bookMapper.convertTrendingBook(trendingBook);

        assertEquals("https://covers.openlibrary.org/b/id/12345-M.jpg", convertedBook.getCoverURL());
        System.out.println("Original coverURL: " + trendingBook.getCoverUrl());
        System.out.println("Converted book coverURL: " + convertedBook.getCoverURL());
    }
}