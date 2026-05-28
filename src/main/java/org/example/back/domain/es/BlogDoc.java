package org.example.back.domain.es;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BlogDoc {

    private Long id;

    private String title;

    private String content;

    private String coverUrl;

    private Long authorId;

    private Long recipeId;

    private Integer categoryId;

    private Integer status;

    private Integer likeCount;

    private Integer commentCount;

    private Integer favoriteCount;

    private String createdAt;
}
