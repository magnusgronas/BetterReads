package com.br.betterreads.service;

import com.br.betterreads.model.Book;
import com.br.betterreads.model.OpenLibraryTrendingResponse;
import com.br.betterreads.repository.BookRepository;
import com.br.betterreads.util.BookMapper;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BookService {

    private static final long CACHE_DURATION_HOURS = 24;
    private final BookRepository bookRepo;
    private final ApiService apiService;
    private final BookMapper bookMapper;
    private final IsbnService isbnService;

    public BookService(BookRepository bookRepo, ApiService apiService, BookMapper bookMapper, IsbnService isbnService) {
        this.bookRepo = bookRepo;
        this.apiService = apiService;
        this.bookMapper = bookMapper;
        this.isbnService = isbnService;
    }

    @Transactional
    public Book searchBookByIsbn(String isbn) {
        List<Book> books = bookRepo.findByIsbn(isbn);

        if (!books.isEmpty()) {
            return books.getFirst();
        } else {
            Book apiBook = apiService.fetchBookFromApi(isbn);
            if (apiBook != null) {
                bookRepo.save(apiBook);
                return apiBook;
            }
            return null;
        }
    }

    @Transactional
    public List<Book> searchBooksByTitle(String title) {
        List<Book> books = bookRepo.findByTitle(title);
        List<Book> apiBooks = apiService.searchBookByTitle(title);

        return getBooks(books, apiBooks);
    }

    @Transactional
    public List<Book> searchBooksByAuthor(String author) {
        List<Book> books = bookRepo.findBookByAuthor(author);
        List<Book> apiBooks = apiService.searchBookByAuthor(author);

        return getBooks(books, apiBooks);
    }

    private List<Book> getBooks(List<Book> books, List<Book> apiBooks) {
        if (!apiBooks.isEmpty()) {
            Set<String> isbns = books.stream()
                    .map(Book::getIsbn)
                    .collect(Collectors.toSet());

            List<Book> uniqueApiBooks = apiBooks.stream()
                    .filter(book -> !isbns.contains(book.getIsbn()))
                    .toList();

            if (!uniqueApiBooks.isEmpty()) {
                bookRepo.saveAll(uniqueApiBooks);
                books.addAll(uniqueApiBooks);
            }
        }

        return apiService.deduplicateBooks(books);
    }

    @Transactional
    public List<Book> searchBooks(String query, String searchType) {

        return switch (searchType) {
            case "title" -> searchBooksByTitle(query);
            case "author" -> searchBooksByAuthor(query);
            case "isbn" -> {
                Book book = searchBookByIsbn(query);
                yield book != null ? List.of(book) : List.of();
            }
            default -> List.of();
        };
    }

    @Transactional
    public List<Book> displayTrending(int limit) {
        List<Book> cachedBooks = bookRepo.findByLastSyncAfterAndTrendingTrue(
                LocalDateTime.now().minusHours(CACHE_DURATION_HOURS)
        );

        if (!cachedBooks.isEmpty()) {
            System.out.println("Using " + cachedBooks.size() + " cached trending books");
            return cachedBooks.stream().limit(limit).collect(Collectors.toList());
        }

        System.out.println("Fetching new trending books from API...");
        List<OpenLibraryTrendingResponse.TrendingBook> trendingApiEntries = apiService.fetchTrendingBooks(limit);
        System.out.println("API returned " + trendingApiEntries.size() + " trending books");

        if (!trendingApiEntries.isEmpty()) {
            bookRepo.resetTrendingFlags();
            String placeholderUrl = "/images/template.avif";

            List<Book> booksToSave = new ArrayList<>();
            int skippedBooks = 0;

            for (OpenLibraryTrendingResponse.TrendingBook trendingEntry : trendingApiEntries) {
                String workId = trendingEntry.getWorkId();
                if (workId == null || workId.isBlank()) {
                    skippedBooks++;
                    System.out.println("Skipping book: Invalid workId - " + trendingEntry.getTitle());
                    continue;
                }

                String isbn = isbnService.fetchIsbnFromWork(workId);
                if (isbn == null || isbn.equals(isbnService.generateFallbackIsbn())) {
                    skippedBooks++;
                    System.out.println("Skipping book: Invalid ISBN for " + trendingEntry.getTitle() + " (workId: " + workId + ")");
                    continue;
                }

                String initialCoverUrl = trendingEntry.getCoverUrl();
                String finalCoverUrl = initialCoverUrl;

                if (placeholderUrl.equals(initialCoverUrl)) {
                    finalCoverUrl = apiService.fetchCoverUrlForIsbn(isbn);
                }

                Optional<Book> existingBookOpt = bookRepo.findByIsbn(isbn).stream().findFirst();
                Book book;

                if (existingBookOpt.isPresent()) {
                    book = existingBookOpt.get();
                    book.setTitle(trendingEntry.getTitle());
                    List<String> authors = trendingEntry.getAuthor_name();
                    book.setAuthor(authors != null && !authors.isEmpty() ? String.join(", ", authors) : "Unknown Author");
                    book.setCoverURL(finalCoverUrl);
                    if(book.getPublicationYear() == null && trendingEntry.getFirst_published_year() != null){
                        book.setPublicationYear(trendingEntry.getFirst_published_year());
                    }
                } else {
                    book = bookMapper.convertTrendingBook(trendingEntry);
                    book.setIsbn(isbn);
                    book.setCoverURL(finalCoverUrl);
                    String desc = apiService.fetchDescriptionFromWorkId(workId);
                    book.setDescription(desc != null ? desc : "No description available");
                }

                book.setTrending(true);
                book.setLastSync(LocalDateTime.now());
                booksToSave.add(book);
            }

            System.out.println("Processed trending books: " + booksToSave.size() + " valid, " + skippedBooks + " skipped");

            if (!booksToSave.isEmpty()) {
                try {
                    return bookRepo.saveAll(booksToSave);
                } catch (Exception e) {
                    System.err.println("Error saving trending books: " + e.getMessage());
                    e.printStackTrace();
                    return List.of();
                }
            }
        }
        System.out.println("No trending books available");
        return List.of();
    }





}
