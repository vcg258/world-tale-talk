package com.worldtaletalk.story.rag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class EvalReportTest {

    @Test
    @DisplayName("유형별과 전체(ALL) 평균이 맞게 계산되고 줄 순서는 처음 나온 유형 순서 마지막이 ALL이며 빈 입력은 예외")
    void averageByTypeTest() {
        List<CaseResult> results = createResults();
        List<TypeSummary> summaries = EvalReport.averageByType(results);

        assertAll(
                () -> assertEquals(3, summaries.size()),
                // name값과 순서 검증
                () -> assertEquals("DIRECT", summaries.getFirst().name()),
                () -> assertEquals("ACTION", summaries.get(1).name()),
                () -> assertEquals("ALL", summaries.getLast().name()),
                // queryCount 검증
                () -> assertEquals(2, summaries.getFirst().queryCount()),
                () -> assertEquals(1, summaries.get(1).queryCount()),
                () -> assertEquals(3, summaries.getLast().queryCount()),
                // recall1 평균 검증
                () -> assertEquals(0.5, summaries.getFirst().recallAvg1()),
                () -> assertEquals(0.0, summaries.get(1).recallAvg1()),
                () -> assertEquals(1.0 / 3, summaries.getLast().recallAvg1(), 1e-9),
                // recall3 평균 검증
                () -> assertEquals(1.0, summaries.getFirst().recallAvg3()),
                () -> assertEquals(0.0, summaries.get(1).recallAvg3()),
                () -> assertEquals(2.0 / 3, summaries.getLast().recallAvg3(), 1e-9),
                // recall5 평균 검증
                () -> assertEquals(1.0, summaries.getFirst().recallAvg5()),
                () -> assertEquals(1.0, summaries.get(1).recallAvg5()),
                () -> assertEquals(1.0, summaries.getLast().recallAvg5()),
                // mrr 평균 검증
                () -> assertEquals(0.75, summaries.getFirst().mrrAvg5()),
                () -> assertEquals(0.25, summaries.get(1).mrrAvg5()),
                () -> assertEquals(1.75 / 3, summaries.getLast().mrrAvg5(), 1e-9),
                // 빈값은 예외처리
                () -> assertThrows(IllegalArgumentException.class, () -> EvalReport.averageByType(List.of()))
        );
    }

    @Test
    @DisplayName("유형별 recall@k 평균과 전체(ALL) 평균이 맞게 계산되고 키 순서는 처음 나온 유형 순서 마지막이 ALL이며 크기 불일치와 빈 입력은 예외")
    void averageRecallAtKByTypeTest() {
        List<RagEvalCase> cases = createEvalCases();
        List<List<String>> rankedTexts = createRankedTexts();
        Map<String, Double> results = EvalReport.averageRecallAtKByType(cases, rankedTexts, 2);

        assertAll(
                // 키 순서: 처음 나온 유형 순서, 마지막이 ALL
                () -> assertEquals(List.of("DIRECT", "ACTION", "ALL"), new ArrayList<>(results.keySet())),
                // 유형별 평균 (DIRECT 3건: 1.0, 0.0, 1.0 / ACTION 1건: 0.5)
                () -> assertEquals(2.0 / 3, results.get("DIRECT"), 1e-9),
                () -> assertEquals(0.5, results.get("ACTION"), 1e-9),
                // ALL은 전체 4건의 평균 (유형 평균의 평균 0.583이 아니고, 마지막 값 0.5도 아님)
                () -> assertEquals(0.625, results.get("ALL"), 1e-9),
                // k가 바뀌면 값도 바뀜 (k=3이면 b의 A와 d의 B가 3위 안에 들어와 4건 모두 1.0)
                () -> assertEquals(1.0,EvalReport.averageRecallAtKByType(cases, rankedTexts, 3).get("ALL"), 1e-9),
                // 크기 불일치와 빈 입력은 예외
                () -> assertThrows(IllegalArgumentException.class,
                        () -> EvalReport.averageRecallAtKByType(cases, rankedTexts.subList(0, 3), 2)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> EvalReport.averageRecallAtKByType(List.of(), List.of(), 2))
        );
    }

    @Test
    @DisplayName("평균 목록을 머리글과 소수점 3자리로 열이 맞춰진 표로 만들고 빈 입력은 예외")
    void formatSummaryTest() {
        List<TypeSummary> summaries = List.of(
                new TypeSummary("DIRECT", 10, 0.5, 2.0 / 3, 1.0, 0.75),
                new TypeSummary("ALL", 43, 0.4651162790697674, 0.7, 0.9651162790697675, 0.0)
        );
        String expected = "name             n     r@1     r@3     r@5    mrr@5\n"
                + "DIRECT          10   0.500   0.667   1.000    0.750\n"
                + "ALL             43   0.465   0.700   0.965    0.000\n";

        assertAll(
                // 머리글, 줄 순서, 소수점 3자리 반올림(2/3 → 0.667), 열 너비를 한 번에 검증
                () -> assertEquals(expected, EvalReport.formatSummary(summaries)),
                // 빈 입력은 예외
                () -> assertThrows(IllegalArgumentException.class, () -> EvalReport.formatSummary(List.of()))
        );
    }

    @Test
    @DisplayName("질문별 결과와 평균 목록을 머리글이 있는 CSV로 반올림 없이 만들고 빈 입력은 예외")
    void csvTest() {
        List<TypeSummary> summaries = List.of(
                new TypeSummary("DIRECT", 10, 0.5, 2.0 / 3, 1.0, 0.75)
        );
        String expectedCases = "id,type,rank,r@1,r@3,r@5,mrr@5\n"
                + "a,DIRECT,1,1.0,1.0,1.0,1.0\n"
                + "b,DIRECT,2,0.0,1.0,1.0,0.5\n"
                + "c,ACTION,4,0.0,0.0,1.0,0.25\n";
        String expectedSummaries = "name,queryCount,r@1,r@3,r@5,mrr@5\n"
                + "DIRECT,10,0.5,0.6666666666666666,1.0,0.75\n";

        assertAll(
                // 질문 순서, 열 순서, 값 그대로(반올림 없음)를 한 번에 검증
                () -> assertEquals(expectedCases, EvalReport.casesToCsv(createResults())),
                () -> assertEquals(expectedSummaries, EvalReport.summariesToCsv(summaries)),
                // 빈 입력은 예외
                () -> assertThrows(IllegalArgumentException.class, () -> EvalReport.casesToCsv(List.of())),
                () -> assertThrows(IllegalArgumentException.class, () -> EvalReport.summariesToCsv(List.of()))
        );
    }

    @Test
    @DisplayName("정답까지의 누적 글자 수 평균과 상위 k개 안에서 못 찾은 질문 수를 구하고 잘못된 입력은 예외")
    void hitCostTest() {
        // a: 1위(3자) / b: 3위(2+1+4=7자) / c: 어느 청크에도 없음 / d: 3위(1+1+2=4자)
        List<RagEvalCase> cases = List.of(
                new RagEvalCase("a", "w", "DIRECT", "q", List.of("가")),
                new RagEvalCase("b", "w", "DIRECT", "q", List.of("나")),
                new RagEvalCase("c", "w", "DIRECT", "q", List.of("라")),
                new RagEvalCase("d", "w", "DIRECT", "q", List.of("다"))
        );
        List<List<String>> rankedTexts = List.of(
                List.of("가가가", "나", "다"),
                List.of("다다", "가", "나나나나"),
                List.of("가", "나", "다"),
                List.of("가", "나", "다다")
        );
        HitCost k3 = EvalReport.hitCost(cases, rankedTexts, 3);
        HitCost k2 = EvalReport.hitCost(cases, rankedTexts, 2);
        HitCost allMissing = EvalReport.hitCost(cases.subList(2, 3), rankedTexts.subList(2, 3), 3);

        assertAll(
                // k=3: a, b, d를 찾음 → (3 + 7 + 4) / 3, c만 못 찾음
                () -> assertEquals(14.0 / 3, k3.avgChars(), 1e-9),
                () -> assertEquals(1, k3.notFoundCount()),
                () -> assertEquals(4, k3.queryCount()),
                // k=2: 3위인 b, d는 인정되지 않아 a만 남음 → 평균 3, 못 찾은 질문 3건
                () -> assertEquals(3.0, k2.avgChars(), 1e-9),
                () -> assertEquals(3, k2.notFoundCount()),
                // 찾은 질문이 하나도 없으면 평균은 NaN
                () -> assertTrue(Double.isNaN(allMissing.avgChars())),
                () -> assertEquals(1, allMissing.notFoundCount()),
                // 잘못된 입력은 예외
                () -> assertThrows(IllegalArgumentException.class, () -> EvalReport.hitCost(cases, rankedTexts.subList(0, 3), 3)),
                () -> assertThrows(IllegalArgumentException.class, () -> EvalReport.hitCost(List.of(), List.of(), 3)),
                () -> assertThrows(IllegalArgumentException.class, () -> EvalReport.hitCost(cases, rankedTexts, 0))
        );
    }

    // 테스트용 더미 값 추가 헬퍼 (질문 4건: 정답 문구는 청크 텍스트 "A"처럼 한 글자로 둠)
    private static List<RagEvalCase> createEvalCases() {
        return List.of(
                new RagEvalCase("a", "w", "DIRECT", "q", List.of("A")),
                new RagEvalCase("b", "w", "DIRECT", "q", List.of("A")),
                new RagEvalCase("c", "w", "DIRECT", "q", List.of("A")),
                new RagEvalCase("d", "w", "ACTION", "q", List.of("A", "B"))
        );
    }

    // 질문과 같은 순서로 대응하는 검색 순위 텍스트 (a: A가 1위, b: A가 3위, c: A가 2위, d: A가 1위 B가 3위)
    private static List<List<String>> createRankedTexts() {
        return List.of(
                List.of("A", "B", "C"),
                List.of("B", "C", "A"),
                List.of("B", "A", "C"),
                List.of("A", "C", "B")
        );
    }

    // 테스트용 더미 값 추가 헬퍼
    private static List<CaseResult> createResults() {
        List<CaseResult> results = new ArrayList<>();
        CaseResult caseResult1 = new CaseResult(
                "a",
                "DIRECT",
                1,
                1.0,
                1.0,
                1.0,
                1.0
        );
        CaseResult caseResult2 = new CaseResult(
                "b",
                "DIRECT",
                2,
                0.0,
                1.0,
                1.0,
                0.5
        );
        CaseResult caseResult3 = new CaseResult(
                "c",
                "ACTION",
                4,
                0.0,
                0.0,
                1.0,
                0.25
        );
        results.add(caseResult1);
        results.add(caseResult2);
        results.add(caseResult3);
        return results;
    }
}
