package com.wickedgoth.shopstream.search;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.query.Criteria;
import org.springframework.data.elasticsearch.core.query.CriteriaQuery;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/search")
public class SearchController {
    private final ElasticsearchOperations elasticsearch;

    public SearchController(ElasticsearchOperations elasticsearch) { this.elasticsearch = elasticsearch; }

    @GetMapping
    public List<ProductDocument> search(
            @RequestParam(defaultValue = "") String text,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Double minPrice,
            @RequestParam(required = false) Double maxPrice,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        if (page < 0 || size < 1 || size > 50) throw new IllegalArgumentException("page must be 0 or more and size must be 1-50");

        Criteria criteria = text.isBlank()
                ? new Criteria("name").exists()
                : new Criteria("name").matches(text).or("description").matches(text);
        if (category != null && !category.isBlank()) criteria = criteria.and("category").is(category);
        if (minPrice != null) criteria = criteria.and("price").greaterThanEqual(minPrice);
        if (maxPrice != null) criteria = criteria.and("price").lessThanEqual(maxPrice);

        CriteriaQuery query = new CriteriaQuery(criteria);
        query.setPageable(PageRequest.of(page, size));
        return elasticsearch.search(query, ProductDocument.class).stream()
                .map(SearchHit::getContent)
                .toList();
    }
}
