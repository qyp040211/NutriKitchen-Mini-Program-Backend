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
public class UserDoc {

    private Long id;

    private String nickname;

    private String avatarUrl;

    private String bio;

    private Integer followerCount;
}
