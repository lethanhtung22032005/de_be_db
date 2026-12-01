-- I1. Phim thể loại ACTION: khởi chiếu mới nhất trước, cùng ngày theo title tăng dần.
SELECT title, release_date
FROM movies
WHERE genre = 'ACTION'
ORDER BY release_date DESC, title ASC;
