package com.br.betterreads;

import com.br.betterreads.model.Book;
import com.br.betterreads.model.OpenLibraryTrendingResponse;
import com.br.betterreads.util.BookMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
public class BookMapperTest {

    @InjectMocks
    private BookMapper bookMapper;

    @Test
    void convertTrendingBookshouldSetCorrectCoverUrl() {

        OpenLibraryTrendingResponse.TrendingBook trendingBook = new OpenLibraryTrendingResponse.TrendingBook();
        trendingBook.setTitle("Test Book");
        trendingBook.setAuthor_name(List.of("Test Author"));
        trendingBook.setFirst_published_year(2021);
        trendingBook.setCover_i(12345);

        Book result = bookMapper.convertTrendingBook(trendingBook);

        assertNotNull(result);
        assertEquals("Test Book", result.getTitle());
        assertEquals("Test Author", result.getAuthor());
        assertEquals(2021, result.getPublicationYear());
        assertEquals("https://covers.openlibrary.org/b/id/12345-M.jpg", result.getCoverURL());
    }

    @Test
    void convertTrendingBookShouldSetDefaultCoverUrl() {
        OpenLibraryTrendingResponse.TrendingBook trendingBook = new OpenLibraryTrendingResponse.TrendingBook();
        trendingBook.setTitle("Test Book");
        trendingBook.setAuthor_name(List.of("Test Author"));
        trendingBook.setCover_i(null);

        Book result = bookMapper.convertTrendingBook(trendingBook);

        assertNotNull(result);
        assertEquals("/images/template.avif", result.getCoverURL());
    }

    @Test
    void convertTrendingBookShouldJoinAuthorsWithComma() {
        OpenLibraryTrendingResponse.TrendingBook trendingBook = new OpenLibraryTrendingResponse.TrendingBook();
        trendingBook.setTitle("Test Book");
        trendingBook.setAuthor_name(Arrays.asList("Author 1", "Author 2", "Author 3"));
        trendingBook.setCover_i(12345);

        Book result = bookMapper.convertTrendingBook(trendingBook);

        assertEquals("Author 1, Author 2, Author 3", result.getAuthor());
    }

    @Test
    void convertTrendingBookShouldSetUnknownAuthor() {
        OpenLibraryTrendingResponse.TrendingBook trendingBook = new OpenLibraryTrendingResponse.TrendingBook();
        trendingBook.setTitle("Test Book");
        trendingBook.setAuthor_name(null);

        Book result = bookMapper.convertTrendingBook(trendingBook);

        assertEquals("Unknown", result.getAuthor());
    }

    @Test
    public void debugOpenLibraryResponseStructure() {
        RestTemplate restTemplate = new RestTemplate();
        String apiUrl = "https://openlibrary.org/trending/weekly.json?limit=5";

        ResponseEntity<String> rawResponse = restTemplate.exchange(
                apiUrl, HttpMethod.GET, null, String.class);
        System.out.println("Raw JSON structure: " + rawResponse.getBody());

        ResponseEntity<OpenLibraryTrendingResponse> mappedResponse = restTemplate.exchange(
                apiUrl, HttpMethod.GET, null, OpenLibraryTrendingResponse.class);
        OpenLibraryTrendingResponse responseObj = mappedResponse.getBody();

        if (responseObj != null && responseObj.getWorks() != null && !responseObj.getWorks().isEmpty()) {
            OpenLibraryTrendingResponse.TrendingBook firstBook = responseObj.getWorks().get(0);
            System.out.println("First book title: " + firstBook.getTitle());
            System.out.println("First book cover_i: " + firstBook.getCover_i());
            System.out.println("First book cover URL: " + firstBook.getCoverUrl());
        } else {
            System.out.println("Failed to map response or no books found");
        }
    }
}