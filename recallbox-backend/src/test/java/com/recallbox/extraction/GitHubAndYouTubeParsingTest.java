package com.recallbox.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GitHubAndYouTubeParsingTest {

    @Test
    void parsesGitHubRepositoryUrls() {
        assertThat(GitHubExtractor.parse("https://github.com/spring-projects/spring-boot")).contains(new GitHubExtractor.Repo("spring-projects", "spring-boot"));
        assertThat(GitHubExtractor.parse("https://github.com/a/b/tree/main/src")).contains(new GitHubExtractor.Repo("a", "b"));
        assertThat(GitHubExtractor.parse("https://github.com/a/b.git")).contains(new GitHubExtractor.Repo("a", "b"));
        assertThat(GitHubExtractor.parse("https://github.com/just-a-user")).isEmpty();
        assertThat(GitHubExtractor.parse("https://github.com/orgs/foo")).isEmpty();
        assertThat(GitHubExtractor.parse("https://github.com/")).isEmpty();
    }

    @Test
    void parsesYouTubeVideoIds() {
        assertThat(YouTubeExtractor.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ")).contains("dQw4w9WgXcQ");
        assertThat(YouTubeExtractor.videoId("https://www.youtube.com/watch?feature=share&v=dQw4w9WgXcQ&t=1")).contains("dQw4w9WgXcQ");
        assertThat(YouTubeExtractor.videoId("https://youtu.be/dQw4w9WgXcQ?si=abc")).contains("dQw4w9WgXcQ");
        assertThat(YouTubeExtractor.videoId("https://www.youtube.com/shorts/dQw4w9WgXcQ")).contains("dQw4w9WgXcQ");
        assertThat(YouTubeExtractor.videoId("https://www.youtube.com/embed/dQw4w9WgXcQ")).contains("dQw4w9WgXcQ");
        assertThat(YouTubeExtractor.videoId("https://www.youtube.com/@somechannel")).isEmpty();
        assertThat(YouTubeExtractor.videoId("https://www.youtube.com/watch?v=short")).isEmpty();
    }
}
