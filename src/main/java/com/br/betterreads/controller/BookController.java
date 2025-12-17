package com.br.betterreads.controller;

import com.br.betterreads.model.Book;
import com.br.betterreads.model.OpenLibraryTrendingResponse;
import com.br.betterreads.model.Review;
import com.br.betterreads.model.User;
import com.br.betterreads.model.collection.Collection;
import com.br.betterreads.repository.BookRepository;
import com.br.betterreads.repository.CollectionRepository;
import com.br.betterreads.repository.ReviewRepository;
import com.br.betterreads.service.ApiService;
import com.br.betterreads.service.BookService;
import com.br.betterreads.service.ReviewService;
import com.br.betterreads.service.UserService;
import com.br.betterreads.util.BookMapper;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Controller
public class BookController {

    private final BookRepository bookRepo;
    private final BookService bookService;
    private final ApiService apiService;
    private final UserService userService;
    private final ReviewRepository reviewRepository;
    private final CollectionRepository collectionRepository;
    private final ReviewService reviewService;
    private final BookMapper bookMapper;



    public BookController(BookService bookService, ApiService apiService, BookRepository bookRepo, UserService userService, ReviewRepository reviewRepository, CollectionRepository collectionRepository, ReviewService reviewService, BookMapper bookMapper) {
        this.bookService = bookService;
        this.apiService = apiService;
        this.bookRepo = bookRepo;
        this.userService = userService;
        this.reviewRepository = reviewRepository;
        this.collectionRepository = collectionRepository;
        this.reviewService = reviewService;
        this.bookMapper = bookMapper;
    }

    @GetMapping("/home")
    public String getHomePage(Model model, HttpSession session) {
        User loggedInUser = userService.getLoggedInUser(session);
        if (loggedInUser != null) {
            model.addAttribute("user", loggedInUser);
        }

        List<OpenLibraryTrendingResponse.TrendingBook> trendingApiBooks = apiService.fetchTrendingBooks(20);
        List<Book> trendingBooks = trendingApiBooks.stream()
                .map(trendingBook -> {
                    String title = trendingBook.getTitle();
                    String author = (trendingBook.getAuthor_name() != null && !trendingBook.getAuthor_name().isEmpty())
                            ? String.join(", ", trendingBook.getAuthor_name())
                            : "Unknown";
                    Optional<Book> existingBook = bookRepo.findFirstByTitleAndAuthor(title, author);

                    if (existingBook.isPresent() && existingBook.get().getIsbn() != null) {
                        Book book = existingBook.get();
                        if (book.getCoverURL() == null || book.getCoverURL().equals("/images/template.avif")) {
                            book.setCoverURL(trendingBook.getCoverUrl());
                        }
                        book.setTrending(true);
                        return bookRepo.save(book);
                    } else {
                        Book newBook = bookMapper.convertTrendingBook(trendingBook);
                        newBook.setTrending(true);
                        return newBook;
                    }
                })
                .filter(book -> book.getTitle() != null && !book.getTitle().isEmpty())
                .filter(book -> book.getIsbn() != null && !book.getIsbn().isEmpty())
                .collect(Collectors.toList());

        model.addAttribute("books", trendingBooks);
        return "BetterReads";
    }

    @GetMapping("/search")
    public String searchBook(
            @RequestParam String query,
            @RequestParam(defaultValue = "isbn") String searchType, Model model,
            HttpSession session) {

        User loggedInUser = userService.getLoggedInUser(session);

        if (loggedInUser != null) {
            model.addAttribute("user", loggedInUser);
        }

        if (searchType.equals("isbn")) {
            Book book = bookService.searchBookByIsbn(query);
            if (book != null) {
                model.addAttribute("book", book);
                return "Bok";
            }
        } else {
            List<Book> books = bookService.searchBooks(query, searchType);
            if (!books.isEmpty()) {
                if (books.size() == 1) {
                    model.addAttribute("book", books.getFirst());
                    return "Bok";
                }
                model.addAttribute("books", books);
                model.addAttribute("query", query);
                return "searchResults";
            }
        }
        model.addAttribute("error", "No books found for: " + query);
        return "searchError";
    }

    @GetMapping("/browse")
    public String browse() {
        return "searchResults";
    }

    @GetMapping("/book")
    public String viewBook(@RequestParam String isbn, Model model, HttpSession session) {
        Book book = bookService.searchBookByIsbn(isbn);
        User loggedInUser = userService.getLoggedInUser(session);

        if (book == null) {
            model.addAttribute("error", "No book found for: " + isbn);
            return "searchError";
        }

        List<Review> reviews = reviewRepository.findByBook(book);
        if(!reviews.isEmpty()) {
            model.addAttribute("reviews", reviews);
        }

        double avgRating = reviewService.getAvgRating(book);
        model.addAttribute("avgRating", avgRating);

        int reviewCount = reviews.size();
        model.addAttribute("reviewCount", reviewCount);

        if (loggedInUser != null) {
            model.addAttribute("user", loggedInUser);

            Collection inCollection = collectionRepository.findCollectionByUserAndBook(loggedInUser, book).orElse(null);
            model.addAttribute("inCollection", inCollection);

            List<Review> userReviews = reviewRepository.getReviewByUserAndBook(loggedInUser, book);
            model.addAttribute("existingReview", !userReviews.isEmpty() ? userReviews.get(0) : new Review());
        } else {
            model.addAttribute("review", new Review());
        }

        session.setAttribute("redirectUrl", "/book?isbn=" + isbn);
        String cUrl = book.getCoverURL();
        book.setCoverURL(cUrl.replace("-M", "-L"));
        model.addAttribute("book", book);
        return "Bok";
    }
}
