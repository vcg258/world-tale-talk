package com.worldtaletalk.session.domain;

import com.worldtaletalk.chat.domain.ChatMessagesEntity;
import com.worldtaletalk.global.basetime.BaseTimeEntity;
import com.worldtaletalk.inventory.domain.SessionItemsEntity;
import com.worldtaletalk.persona.domain.PersonasEntity;
import com.worldtaletalk.rating.domain.WorldRatingsEntity;
import com.worldtaletalk.stat.domain.SessionStatLogsEntity;
import com.worldtaletalk.stat.domain.SessionStatSnapshotsEntity;
import com.worldtaletalk.user.domain.user.UserEntity;
import com.worldtaletalk.world.domain.WorldsEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.List;

@Entity
@Getter
@Builder
@ToString
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "story_sessions",
        indexes = {
        @Index(name = "idx_story_sessions_user_id", columnList = "user_id"),
        @Index(name = "idx_story_sessions_world_id", columnList = "world_id"),
        @Index(name = "idx_story_sessions_persona_id", columnList = "persona_id"),
        @Index(name = "idx_story_sessions_status", columnList = "status")
})
public class StorySessionsEntity extends BaseTimeEntity {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id private Long id;

    @Builder.Default
    @Column(nullable = false, length = 15)
    @Enumerated(EnumType.STRING)
    private SessionStatus status = SessionStatus.IN_PROGRESS; // 세션 상태 (IN_PROGRESS, ENDING, EPILOGUE, COMPLETED, ABANDONED)

    @Builder.Default
    @Column(nullable = false)
    private int currentTurn = 0; // 현재 턴 수

    @Enumerated(EnumType.STRING)
    @Column(length = 15)
    private EndingType endingType; // 도달한 엔딩 유형 (null = 아직 엔딩 아님)

    @Column(length = Integer.MAX_VALUE)
    private String runningSummary; // 지정 턴마다 갱신되는 스토리 요약본

    @Builder.Default
    @Column(nullable = false)
    private boolean hiddenByUser = false; // 세션 삭제 여부

    /* FK (부모) */
    @ToString.Exclude
    @OneToMany(mappedBy = "storySession")
    private List<SessionStatLogsEntity> sessionStatLogEntities;

    @ToString.Exclude
    @OneToMany(mappedBy = "storySession")
    private List<ChatMessagesEntity> chatMessagesEntities;

    @ToString.Exclude
    @OneToMany(mappedBy = "storySession")
    private List<SessionItemsEntity> sessionItemsEntities;

    @ToString.Exclude
    @OneToMany(mappedBy = "storySession")
    private List<WorldRatingsEntity> worldRatings;

    @ToString.Exclude
    @OneToOne(mappedBy = "storySession")
    private SessionStatSnapshotsEntity sessionStatSnapshotsEntities;

    /* FK (자식) */
    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_story_sessions_user"))
    private UserEntity users;

    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "world_id", nullable = false, foreignKey = @ForeignKey(name = "fk_story_sessions_world"))
    private WorldsEntity worlds;

    @ToString.Exclude
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "persona_id", nullable = false, foreignKey = @ForeignKey(name = "fk_story_sessions_persona"))
    private PersonasEntity personas;

    /* 도메인 행위 메서드 */

    /**
     * 세션 생성 (새게임)
     *
     * @param users 유저 정보 FK
     * @param worlds 세계관 정보 FK
     * @param personas 페르소나 정보 FK
     * @return 생성할 새션 정보
     */
    public static StorySessionsEntity createSession(
            UserEntity users,
            WorldsEntity worlds,
            PersonasEntity personas
    ) {
        if (users == null || worlds == null || personas == null) {
            throw new IllegalArgumentException("회원과 세계관, 페르소나는 필수 값입니다.");
        }
        return StorySessionsEntity.builder()
                .users(users)
                .worlds(worlds)
                .personas(personas)
                .build();
    }

    /**
     * 다음턴 넘어갈때 턴수 상승
     */
    public void turnUp() {
        this.currentTurn++;
    }

    /**
     * 만약 LLM 호출을 실패 했을 경우 원상복구 차원
     */
    public void turnDown() {
        if (this.currentTurn > 0) {
            this.currentTurn--;
        }
    }

    /**
     * 세션 상태 변경
     *
     * @param sessionStatus 세션 상태 ENUM
     */
    public void changeInformationByStorySession(SessionStatus sessionStatus) {
        this.status = sessionStatus;
    }

    /**
     * 세션 엔딩 변경
     *
     * @param endingType 세션 상태 ENUM
     */
    public void changeInformationByEndingType(EndingType endingType) {
        this.endingType = endingType;
    }

    /**
     * 스토리 요약 갱신
     *
     * @param runningSummary 진행중인 스토리 요약
     */
    public void changeRunningSummary(String runningSummary) {
        this.runningSummary = runningSummary;
    }

    /**
     * 회원이 세션을 삭제 했을경우 처리 (관리자는 다시 복구 할 수 도 있도록 반전처리함)
     */
    public void changeHiddenByUser() {
        this.hiddenByUser = !this.hiddenByUser;
    }
}
