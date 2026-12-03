package com.worldtaletalk.story.rag;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 질문별 채점 결과(CaseResult)를 유형별과 전체로 묶어서 평균 점수표로 만드는 유틸
 * (질문 1건의 점수만 봐서는 어느 유형이 약한지 알 수 없어서 유형별로 묶어 비교하기 위함)
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EvalReport {
    /**
     * 질문별 결과를 유형별로 묶어 평균을 내고 마지막에 전체(ALL) 평균을 붙임
     * 유형 줄의 순서는 입력에 처음 나온 유형 순서이고, ALL은 유형 평균의 평균이 아니라
     * 전체 질문을 한꺼번에 평균 낸 값임 (질문이 3건뿐인 유형이 전체 점수의 25%를 좌우하지 않게 하기 위함)
     *
     * @param caseResults 질문별 채점 결과
     * @return 유형별 평균 줄들과 마지막 ALL 줄
     * @throws IllegalArgumentException 채점 결과가 비어 있는 경우
     */
    static List<TypeSummary> averageByType(List<CaseResult> caseResults) {
        Map<String, List<CaseResult>> byType = new LinkedHashMap<>();
        List<TypeSummary> summaries = new ArrayList<>();

        for (CaseResult caseResult : caseResults) {
            byType.computeIfAbsent(caseResult.type(), t -> new ArrayList<>()).add(caseResult);
        }
        for (Map.Entry<String, List<CaseResult>> entry : byType.entrySet()) {
            String type = entry.getKey();
            List<CaseResult> results = entry.getValue();
            TypeSummary summary = summarize(type, results);
            summaries.add(summary);
        }
        summaries.add(summarize("ALL", caseResults));
        return summaries;
    }

    static CaseResult scoreCase(RagEvalCase ragEvalCase, List<String> rankedTexts) {
        List<String> anchors = ragEvalCase.expectedAnchors();
        int rank = RetrievalMetrics.firstRelevantRank(rankedTexts, anchors);
        double mrrAt5 = RetrievalMetrics.reciprocalRankAtK(rank, WorldSettingRetriever.DEFAULT_TOP_K);
        double recall1 = RetrievalMetrics.recallAtK(rankedTexts, anchors, 1);
        double recall3 = RetrievalMetrics.recallAtK(rankedTexts, anchors, 3);
        double recall5 = RetrievalMetrics.recallAtK(rankedTexts, anchors, 5);

        return new CaseResult(
                ragEvalCase.id(),
                ragEvalCase.type(),
                rank,
                recall1,
                recall3,
                recall5,
                mrrAt5
        );
    }

    static Map<String, Double> averageRecallAtKByType(
            List<RagEvalCase> ragEvalCases,
            List<List<String>> rankedTexts,
            int k
    ) {
        Map<String, Double> results = new LinkedHashMap<>();
        Map<String, List<Double>> byType = new LinkedHashMap<>();
        List<Double> recalls = new ArrayList<>();

        if (ragEvalCases.size() != rankedTexts.size()) {
            throw new IllegalArgumentException("크기가 다름");
        }
        if (ragEvalCases.isEmpty()) {
            throw new IllegalArgumentException("평균낼 결과가 없음 : " + ragEvalCases);
        }
        for (int i = 0; i < ragEvalCases.size(); i++) {
            double recallAtK = RetrievalMetrics.recallAtK(rankedTexts.get(i), ragEvalCases.get(i).expectedAnchors(), k);
            byType.computeIfAbsent(ragEvalCases.get(i).type(), t -> new ArrayList<>()).add(recallAtK);
            recalls.add(recallAtK);
        }
        for (Map.Entry<String, List<Double>> entry : byType.entrySet()) {
            String type = entry.getKey();
            List<Double> scores = entry.getValue();
            results.put(type, average(scores));
        }
        results.put("ALL", average(recalls));
        return results;
    }

    /**
     * 유형별/전체 평균 목록을 정렬된 표 문자열로 만듦 (점수는 소수점 3자리)
     * 로그에서 줄마다 소수점이 길게 나와 비교하기 어려워서 열을 맞춰 한눈에 보기 위함
     * 로그 찍기와 분리해서 순수 문자열로 만든 이유는 표 모양을 테스트로 확인하기 위함
     *
     * @param summaries 유형별 줄들과 마지막 ALL 줄 (averageByType 결과)
     * @return 머리글 한 줄과 summaries 줄 수만큼의 줄로 된 표 (각 줄 끝은 \n)
     * @throws IllegalArgumentException 평균 목록이 비어 있는 경우
     */
    static String formatSummary(List<TypeSummary> summaries) {
        if (summaries.isEmpty()) {
            throw new IllegalArgumentException("표로 만들 평균이 없음");
        }
        StringBuilder table = new StringBuilder();
        table.append(String.format(Locale.ROOT, "%-12s %5s %7s %7s %7s %8s\n",
                "name", "n", "r@1", "r@3", "r@5", "mrr@5"));
        for (TypeSummary summary : summaries) {
            table.append(String.format(Locale.ROOT, "%-12s %5d %7.3f %7.3f %7.3f %8.3f\n",
                    summary.name(),
                    summary.queryCount(),
                    summary.recallAvg1(),
                    summary.recallAvg3(),
                    summary.recallAvg5(),
                    summary.mrrAvg5()));
        }
        return table.toString();
    }

    /**
     * 질문별 채점 결과를 CSV 문자열로 만듦 (스프레드시트로 열어 정렬, 비교하려고 파일로 남기기 위함)
     * 점수는 표와 달리 반올림하지 않고 그대로 적음 (나중에 다시 계산해도 값이 어긋나지 않게 하기 위함)
     * id와 유형에는 쉼표가 없다고 보고 따옴표 처리는 하지 않음
     *
     * @param caseResults 질문별 채점 결과
     * @return 머리글 한 줄과 질문마다 한 줄 (각 줄 끝은 \n)
     * @throws IllegalArgumentException 채점 결과가 비어 있는 경우
     */
    static String casesToCsv(List<CaseResult> caseResults) {
        if (caseResults.isEmpty()) {
            throw new IllegalArgumentException("CSV로 만들 채점 결과가 없음");
        }
        StringBuilder csv = new StringBuilder("id,type,rank,r@1,r@3,r@5,mrr@5\n");
        for (CaseResult caseResult : caseResults) {
            csv.append(caseResult.id()).append(',')
                    .append(caseResult.type()).append(',')
                    .append(caseResult.rank()).append(',')
                    .append(caseResult.recallAt1()).append(',')
                    .append(caseResult.recallAt3()).append(',')
                    .append(caseResult.recallAt5()).append(',')
                    .append(caseResult.mrrAt5()).append('\n');
        }
        return csv.toString();
    }

    /**
     * 유형별/전체 평균 목록을 CSV 문자열로 만듦 (점수는 반올림하지 않고 그대로 적음)
     *
     * @param summaries 유형별 줄들과 마지막 ALL 줄
     * @return 머리글 한 줄과 평균 줄 수만큼의 줄 (각 줄 끝은 \n)
     * @throws IllegalArgumentException 평균 목록이 비어 있는 경우
     */
    static String summariesToCsv(List<TypeSummary> summaries) {
        if (summaries.isEmpty()) {
            throw new IllegalArgumentException("CSV로 만들 평균이 없음");
        }
        StringBuilder csv = new StringBuilder("name,queryCount,r@1,r@3,r@5,mrr@5\n");
        for (TypeSummary summary : summaries) {
            csv.append(summary.name()).append(',')
                    .append(summary.queryCount()).append(',')
                    .append(summary.recallAvg1()).append(',')
                    .append(summary.recallAvg3()).append(',')
                    .append(summary.recallAvg5()).append(',')
                    .append(summary.mrrAvg5()).append('\n');
        }
        return csv.toString();
    }

    /**
     * 질문마다 정답 문구가 처음 나온 순위까지의 글자 수를 합해서 평균을 내고, 상위 k개 안에서 못 찾은 질문 수를 셈
     * 청크 크기가 달라도 같은 단위(글자)로 "정답을 찾기까지 읽는 양"을 비교하려고 만듦
     * 정답 순위가 k보다 뒤이거나 없으면 못 찾은 질문으로 세고 평균에서는 뺌 (순위 밖의 글자 수는 모델이 받지 못하기 때문)
     * 전체 질문 평균만 구하고 유형별로는 나누지 않음
     *
     * @param ragEvalCases 평가 질문 목록
     * @param rankedTexts  질문과 같은 순서로 대응하는 검색 순위 텍스트 (유사도 높은 순)
     * @param k            상위 몇 개까지 인정할지
     * @return 평균 누적 글자 수(찾은 질문이 없으면 NaN), 못 찾은 질문 수, 전체 질문 수
     * @throws IllegalArgumentException 질문과 순위 텍스트의 개수가 다르거나, 비어 있거나, k가 1보다 작은 경우
     */
    static HitCost hitCost(List<RagEvalCase> ragEvalCases, List<List<String>> rankedTexts, int k) {
        if (ragEvalCases.size() != rankedTexts.size()) {
            throw new IllegalArgumentException("크기가 다름");
        }
        if (ragEvalCases.isEmpty()) {
            throw new IllegalArgumentException("계산할 질문이 없음");
        }
        if (k < 1) {
            throw new IllegalArgumentException("k는 1 이상이어야 함 k : " + k);
        }
        List<Integer> chars = new ArrayList<>();
        int notFound = 0;
        for (int i = 0; i < ragEvalCases.size(); i++) {
            List<String> texts = rankedTexts.get(i);
            int rank = RetrievalMetrics.firstRelevantRank(texts, ragEvalCases.get(i).expectedAnchors());
            if (rank < 1 || rank > k) {
                notFound++;
                continue;
            }
            chars.add(texts.subList(0, rank).stream().mapToInt(String::length).sum());
        }
        double avgChars = chars.isEmpty() ? Double.NaN : chars.stream().mapToInt(Integer::intValue).average().getAsDouble();
        return new HitCost(avgChars, notFound, ragEvalCases.size());
    }

    /* Helper Method */

    /**
     * 점수 목록의 평균을 구함 (유형별 줄과 ALL 줄을 같은 방식으로 계산하려고 분리함)
     * 호출하는 쪽에서 목록이 비어 있지 않음을 이미 보장하므로 빈 목록 검사는 하지 않음
     *
     * @param scores 평균을 낼 점수 목록
     * @return 평균 점수
     */
    private static double average(List<Double> scores) {
        return scores.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
    }

    /**
     * 결과 목록 하나의 recall@1/3/5와 MRR@5 평균을 구해 한 줄(TypeSummary)로 만듦
     * (유형별 줄과 전체 줄을 같은 방식으로 계산하려고 분리함)
     *
     * @param name        줄 이름 (유형 이름 또는 ALL)
     * @param caseResults 평균을 낼 채점 결과
     * @return 평균 점수 한 줄
     * @throws IllegalArgumentException 결과가 비어 있는 경우 (평균을 0.0으로 두면 오류가 가려지기 때문)
     */
    private static TypeSummary summarize(String name, List<CaseResult> caseResults) {
        if (caseResults.isEmpty()) {
            throw new IllegalArgumentException("평균낼 결과가 없음 name : " + name);
        }
        double recall1 = caseResults.stream().mapToDouble(CaseResult::recallAt1).average().orElse(0.0);
        double recall3 = caseResults.stream().mapToDouble(CaseResult::recallAt3).average().orElse(0.0);
        double recall5 = caseResults.stream().mapToDouble(CaseResult::recallAt5).average().orElse(0.0);
        double mrr5 = caseResults.stream().mapToDouble(CaseResult::mrrAt5).average().orElse(0.0);

        return new TypeSummary(
                name,
                caseResults.size(),
                recall1,
                recall3,
                recall5,
                mrr5
        );
    }
}