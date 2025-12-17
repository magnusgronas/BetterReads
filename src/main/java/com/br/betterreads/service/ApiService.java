package com.br.betterreads.service;

import com.br.betterreads.model.Book;
import com.br.betterreads.model.OpenLibraryTrendingResponse;
import com.br.betterreads.util.BookMapper;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


@Service
public class ApiService {

    private final OpenLibraryClient openLibraryClient;
    private final BookProcessingService bookProcessingService;
    private final CacheService cacheService;
    private final RestTemplate restTemplate;

    public ApiService(OpenLibraryClient openLibraryClient,
                      BookProcessingService bookProcessingService,
                      CacheService cacheService, RestTemplate restTemplate) {
        this.openLibraryClient = openLibraryClient;
        this.bookProcessingService = bookProcessingService;
        this.cacheService = cacheService;
        this.restTemplate = restTemplate;
    }

    /**
     * Search for books by title, caching results for up to 30 minutes.
     */
    public List<Book> searchBookByTitle(String title) {
        String cacheKey = "title:" + title.toLowerCase();
        return cacheService.getCachedOrFetch(cacheKey, () ->
                bookProcessingService.processSearchResults(
                        openLibraryClient.searchBooks("title", title),
                        title // pass the query for possible exact-match logic
                )
        );
    }

    /**
     * Search for books by author, caching results for up to 30 minutes.
     */
    public List<Book> searchBookByAuthor(String author) {
        String cacheKey = "author:" + author.toLowerCase();
        return cacheService.getCachedOrFetch(cacheKey, () ->
                bookProcessingService.processSearchResults(
                        openLibraryClient.searchBooks("author", author),
                        author // pass the query for possible exact-match logic
                )
        );
    }

    /**
     * Fetch a single book by ISBN.
     * Retrieve raw data, pass it into BookProcessing for final structuring
     */
    public Book fetchBookFromApi(String isbn) {
        return bookProcessingService.processBookDetails(
                openLibraryClient.fetchBookData(isbn),
                isbn
        );
    }

    /**
     * Fetches trending books from OpenLibrary API
     * @return List of trending books
     */
    public List<OpenLibraryTrendingResponse.TrendingBook> fetchTrendingBooks(int limit) {
        String apiUrl = "https://openlibrary.org/trending/weekly.json?limit=" + limit;

        try {
            ResponseEntity<OpenLibraryTrendingResponse> response = restTemplate.exchange(
                    apiUrl,
                    HttpMethod.GET,
                    null,
                    OpenLibraryTrendingResponse.class
            );

            if (response.getBody() == null || response.getBody().getWorks() == null) {
                return List.of();
            }

            List<OpenLibraryTrendingResponse.TrendingBook> books = response.getBody().getWorks();
            if (!books.isEmpty()) {
                for (int i = 0; i < Math.min(3, books.size()); i++) {
                    OpenLibraryTrendingResponse.TrendingBook book = books.get(i);
                    System.out.println("Book: " + book.getTitle() +
                            ", cover_i: " + book.getCover_i() +
                            ", coverURL: " + book.getCoverUrl());
                }
            }

            return books;
        } catch (Exception e) {
            System.err.println("Error fetching trending books: " + e.getMessage());
            e.printStackTrace();
            return List.of();
        }
    }


    /**
     * Fetch the description for a given work ID (e.g. “/works/OL1234W”).
     */
    public String fetchDescriptionFromWorkId(String workId) {
        return bookProcessingService.extractWorkDescription(
                openLibraryClient.fetchWorkDetails(workId)
        );
    }

    List<Book> deduplicateBooks(List<Book> books) {
        Map<String, List<Book>> booksByTitleAuthor = books.stream()
                .collect(Collectors.groupingBy(book ->
                        (book.getTitle() != null ? book.getTitle().toLowerCase() : "") + "|" +
                                (book.getAuthor() != null ? book.getAuthor().toLowerCase() : "")
                ));

        return booksByTitleAuthor.values().stream()
                .map(this::selectBestEdition)
                .collect(Collectors.toList());
    }

    private Book selectBestEdition(List<Book> editions) {
        for (Book book : editions) {
            if (book.getGenre() != null && book.getGenre().length > 0 &&
                    book.getDescription() != null && !book.getDescription().isEmpty()) {
                return book;
            }
        }

        for (Book book : editions) {
            if (book.getDescription() != null && !book.getDescription().isEmpty()) {
                return book;
            }
        }

        for (Book book : editions) {
            if (book.getGenre() != null && book.getGenre().length > 0) {
                return book;
            }
        }
        return editions.getFirst();
    }

    /**
     * Fetches only the cover URL from the detailed OpenLibrary Books API for a given ISBN.
     * Returns the placeholder path if no cover is found.
     * @param isbn The ISBN of the book.
     * @return The cover URL string (medium or large) or the placeholder path.
     */
    public String fetchCoverUrlForIsbn(String isbn) {
        Map<String, Object> bookApiResponse = openLibraryClient.fetchBookData(isbn);

        if (bookApiResponse == null || !bookApiResponse.containsKey("ISBN:" + isbn)) {
            return "/images/template.avif";
        }

        try {
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.valueToTree(bookApiResponse);
            JsonNode details = root.path("ISBN:" + isbn);

            if (details.isMissingNode()) {
                return "/images/template.avif";
            }

            JsonNode coverNode = details.path("cover");
            if (coverNode.isObject()) {
                String mediumUrl = coverNode.path("medium").asText(null);
                if (mediumUrl != null) return mediumUrl;

                String largeUrl = coverNode.path("large").asText(null);
                if (largeUrl != null) return largeUrl;
                int coverId = details.path("cover_i").asInt(0);
                if (coverId > 0) return "https://covers.openlibrary.org/b/id/" + coverId + "-M.jpg";

            }
            int coverId = details.path("cover_i").asInt(0);
            if (coverId > 0) return "https://covers.openlibrary.org/b/id/" + coverId + "-M.jpg";


        } catch (Exception e) {
            System.err.println("Error parsing cover URL for ISBN " + isbn + ": " + e.getMessage());
        }

        return "/images/template.avif";
    }


}
