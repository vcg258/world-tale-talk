package com.worldtaletalk.story.rag;

/**
 * 정답 문구를 처음 찾기까지 읽어야 하는 글의 양과, 상위 k개 안에서 정답을 못 찾은 질문 수
 * 청크 크기가 달라도 같은 단위(글자)로 비교하려고 만듦 (recall이 1.0 근처에 몰려 크기를 구분할 수 없을 때의 보조 지표)
 *
 * @param avgChars      정답을 찾은 질문들의 평균 누적 글자 수 (정답이 처음 나온 순위까지의 청크 글자 수 합, 작을수록 좋음,
 *                      찾은 질문이 하나도 없으면 NaN)
 * @param notFoundCount 상위 k개 안에서 정답 문구를 하나도 못 찾은 질문 수
 * @param queryCount    전체 질문 수
 */
public record HitCost(
        double avgChars,
        int notFoundCount,
        int queryCount
) {}
