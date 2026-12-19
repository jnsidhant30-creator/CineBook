package com.movieticket.model;

import java.math.BigDecimal;

public class MovieSearchCriteria {
    private String genre;
    private String language;
    private BigDecimal minRating;
    private BigDecimal maxRating;
    private Integer minYear;
    private Integer maxYear;
    private Integer minDuration;
    private Integer maxDuration;
    private String keyword;
    private String similarityKeyword;

    public MovieSearchCriteria() {}

    public String getGenre() { return genre; }
    public void setGenre(String genre) { this.genre = genre; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public BigDecimal getMinRating() { return minRating; }
    public void setMinRating(BigDecimal minRating) { this.minRating = minRating; }

    public BigDecimal getMaxRating() { return maxRating; }
    public void setMaxRating(BigDecimal maxRating) { this.maxRating = maxRating; }

    public Integer getMinYear() { return minYear; }
    public void setMinYear(Integer minYear) { this.minYear = minYear; }

    public Integer getMaxYear() { return maxYear; }
    public void setMaxYear(Integer maxYear) { this.maxYear = maxYear; }

    public Integer getMinDuration() { return minDuration; }
    public void setMinDuration(Integer minDuration) { this.minDuration = minDuration; }

    public Integer getMaxDuration() { return maxDuration; }
    public void setMaxDuration(Integer maxDuration) { this.maxDuration = maxDuration; }

    public String getKeyword() { return keyword; }
    public void setKeyword(String keyword) { this.keyword = keyword; }

    public String getSimilarityKeyword() { return similarityKeyword; }
    public void setSimilarityKeyword(String similarityKeyword) { this.similarityKeyword = similarityKeyword; }
    
    public void validate() {
        if (minRating != null && (minRating.compareTo(BigDecimal.ZERO) < 0 || minRating.compareTo(BigDecimal.TEN) > 0)) {
            minRating = null;
        }
        if (maxRating != null && (maxRating.compareTo(BigDecimal.ZERO) < 0 || maxRating.compareTo(BigDecimal.TEN) > 0)) {
            maxRating = null;
        }
        if (minYear != null && (minYear < 1900 || minYear > 2100)) minYear = null;
        if (maxYear != null && (maxYear < 1900 || maxYear > 2100)) maxYear = null;
        if (minDuration != null && (minDuration <= 0 || minDuration > 1000)) minDuration = null;
        if (maxDuration != null && (maxDuration <= 0 || maxDuration > 1000)) maxDuration = null;
    }
}
