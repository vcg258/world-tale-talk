package com.worldtaletalk.story.rag;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.*;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 평가용 설정집(elfheim.txt)을 eval 전용 worldId로 인덱싱한 뒤, 운영과 같은 WorldSettingRetriever로 검색해서
 * RAG 검색 품질을 확인하기 위한 평가 러너
 * <p>
 * 실제 세계관 청크를 건드리지 않기 위해 테스트마다 평가용 청크를 먼저 삭제하고 끝나면 다시 삭제함
 * (이전 실행이 중간에 중단돼도 평가용 청크가 쌓이지 않게 하기 위함)
 * OpenAI 임베딩 API를 호출하므로 일반 테스트와 구분하려고 rag-eval 태그를 붙임
 */
@Slf4j
@Tag("rag-eval")
@SpringBootTest
public class WorldSettingRetrievalEvalTest {
    @Autowired
    private VectorStore vectorStore;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private WorldSettingRetriever worldSettingRetriever; // 운영과 같은 검색 경로로 평가하기 위해 주입
    @Autowired
    private ObjectMapper objectMapper;
    private static final Long EVAL_WORLD_ID = -1L; // 실제 worldId와 겹치지 않게 음수로 지정(실제값 양수)
    private List<String> chunkTexts; // 청크 번호 리스트 (인덱스)
    private int othersBefore; // 테스트 전 기존(실제 세계관) 청크 수 (테스트 후 변화가 없는지 비교용)
    private static final int RANDOM_TRIALS = 2000;
    private static final long RANDOM_SEED = 42;
    // 운영 indexWorld의 TokenTextSplitter 기본값(800토큰, 350자)과 같은 값 (운영 쪽 상수가 private이라 직접 맞춤)
    private static final int DEFAULT_CHUNK_SIZE = 800;
    private static final int DEFAULT_MIN_CHUNK_SIZE = 350;
    private static final Map<Integer, Integer> CHUNK_SIZE_PLAN = new LinkedHashMap<>();
    static {
        CHUNK_SIZE_PLAN.put(800, 350);
        CHUNK_SIZE_PLAN.put(400, 175);
        CHUNK_SIZE_PLAN.put(200, 90);
    }
    private static final int CONTEXT_BUDGET_CHARS = 4000;
    private static int matchedTopK(int chunkSize) {
        return CONTEXT_BUDGET_CHARS / chunkSize;
    }

    /**
     * 테스트를 시작할때 현재 프로젝트 루트 경로에 존재하는 elfheim.txt를 청킹해서 VectorStore에 넣음
     *
     * @throws IOException 파일 청킹 예외
     */
    @BeforeEach
    void indexEvalWorld() throws IOException {
        reindexEvalWorld(DEFAULT_CHUNK_SIZE, DEFAULT_MIN_CHUNK_SIZE);
    }

    /**
     * 기존 세계관 값들을 건들지 않기 위해 테스트 청크 삭제 메서드
     */
    @AfterEach
    void cleanUp() {
        deleteEvalIndex();
        log.info("평가용 청크 삭제 완료");
    }

    @Test
    @DisplayName("인덱싱하면 6개가 들어가고 삭제하면 0개가 되며 기존 데이터는 기대로")
    void indexAndCleanUp() {
        assertEquals(6, countBySourceId(EVAL_WORLD_ID.toString())); // 평가용 청크가 실제로 들어갔는지
        assertEquals(othersBefore, countOthers()); // 넣는 과정에서 기존 청크가 변하지 않았는지

        deleteEvalIndex();
        assertEquals(0, countBySourceId(EVAL_WORLD_ID.toString())); // 평가용 청크만 삭제됐는지
        assertEquals(othersBefore, countOthers()); // 삭제가 기존 청크를 건드리지 않았는지
    }

    /**
     * 질문 1개로 검색해서 반환 순서, 유사도, 정답 문구의 순위를 확인
     * (점수 평가 전에 검색 파이프라인이 정상 동작하는지 눈으로 확인하기 위함)
     */
    @Test
    @DisplayName("질문 1개로 검색하면 청크가 유사도 순으로 반환된다")
    void searchOrderForOneQuery() {
        String query = "마정석 거래는 하나에 얼마인가?";
        List<String> anchors = List.of("마정석 한 개는 시중에서 금화 두 닢"); // 설정집 원문과 글자까지 같아야 매칭됨

        // 운영 topK(5)가 아니라 청크 수만큼 요청해서 전체 순위를 확인
        List<Document> docs = worldSettingRetriever.retrieve(EVAL_WORLD_ID, query, chunkTexts.size());

        log.info("질문: {} / 반환 {}개", query, docs.size());

        for (int i = 0; i < docs.size(); i++) {
            Document d = docs.get(i);
            // 검색된 텍스트가 원래 몇 번째 청크인지 번호로 변환해서 출력
            log.info("{}위 -> chunk {} (유사도 {})", i + 1, chunkNumberOf(d.getText()), d.getScore());
        }

        List<String> texts = docs.stream().map(Document::getText).toList();
        int rank = RetrievalMetrics.firstRelevantRank(texts, anchors); // 정답 문구가 처음 나온 순위 (없으면 0)
        log.info("정답 순위 {}", rank);

        // 청크가 모두 반환되는지 (모자라면 DB에 평가용 행이 몇 개 남았는지 같이 보여줌)
        assertEquals(chunkTexts.size(), docs.size(),
                "DB의 평가용 행 수=" + countBySourceId(EVAL_WORLD_ID.toString()));
    }

    @Test
    @DisplayName("eval-set.json을 읽으면 43건이 불러와짐")
    void loadEvalCasesReadsAllCases() throws IOException {
        List<RagEvalCase> ragEvalCases = loadEvalCases();

        assertAll(
                () -> assertEquals(43, ragEvalCases.size()), // 현재 평가세트는 43개
                // 첫번째 Id가 e-001로 순서가 정확히 나오는지 확인
                () -> assertEquals("e-001", ragEvalCases.getFirst().id()),
                // expectedAnchors빈값이 존재하는지 아닌지 확인
                () -> assertTrue(ragEvalCases.stream().noneMatch(r -> r.expectedAnchors().isEmpty()),
                        "expectedAnchors가 비어있는 질문 존재함")
        );
    }

    @Test
    @DisplayName("청크에 평가세트JSON에 있는 정답 문구가 모두 들어있으므로 예외가 발생하지 않음")
    void validateAnchorsPassesForEvalSet() throws IOException {
        List<RagEvalCase> ragEvalCases = loadEvalCases();

        assertDoesNotThrow(() -> validateAnchorsExistInChunks(ragEvalCases));
    }

    @Test
    @DisplayName("청크에 평가세트JSON에 있는 정답 문구가 들어있지 않음 예외 발생")
    void validateAnchorsFailsWhenAnchorIsMissing() {
        RagEvalCase ragEvalCase = new RagEvalCase(
                "f-001",
                "321",
                "546",
                "존재하지 않음",
                List.of("존재하지 않는 문구")
        );

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> validateAnchorsExistInChunks(List.of(ragEvalCase)),
                "청크에 없는 정답 문구가 있으면 예외가 발생해야 함"
        );
        assertTrue(e.getMessage().contains(ragEvalCase.id()));
    }

    @Test
    @DisplayName("질문 1건을 채점하면 id와 유형이 그대로 담기고 순위 범위와 recall 순서가 맞게 나옴")
    void evaluateCaseReturnsConsistentMetrics() throws IOException {
        RagEvalCase ragEvalCase = loadEvalCases().getFirst();

        CaseResult caseResult = evaluateCase(ragEvalCase);

        assertAll(
                () -> assertEquals("e-001", caseResult.id()),
                () -> assertEquals("DIRECT", caseResult.type()),
                () -> assertTrue(caseResult.rank() >= 1),
                () -> assertTrue(caseResult.rank() <= chunkTexts.size()),
                () -> assertTrue(caseResult.recallAt1() >= 0.0 && caseResult.recallAt1() <= 1.0),
                () -> assertTrue(caseResult.recallAt3() >= 0.0 && caseResult.recallAt3() <= 1.0),
                () -> assertTrue(caseResult.recallAt5() >= 0.0 && caseResult.recallAt5() <= 1.0),
                () -> assertTrue(caseResult.recallAt1() <= caseResult.recallAt3()),
                () -> assertTrue(caseResult.recallAt3() <= caseResult.recallAt5()),
                () -> assertTrue(caseResult.mrrAt5() >= 0.0 && caseResult.mrrAt5() <= 1.0)
        );
    }

    @Test
    @DisplayName("평가 세트 전체를 채점해서 질문별 결과를 로그로 출력하고 결과 개수와 id 순서가 평가 세트와 같음")
    void runBaseline() throws IOException {
        // 평가 세트 불러오기
        List<RagEvalCase> ragEvalCases = loadEvalCases();
        List<String> answerIdx = ragEvalCases.stream().map(RagEvalCase::id).toList();
        // 정답 문구 오타는 점수 계산 전에 먼저 걸러냄
        validateAnchorsExistInChunks(ragEvalCases);
        // 질문별 채점
        List<CaseResult> results = ragEvalCases.stream().map(result -> evaluateCase(result)).toList();
        List<String> resultIdx = results.stream().map(CaseResult::id).toList();
        // 질문별 rank, recall, mrr 로그
        log.info("------ 질문별 rank, recall, mrr 로그 ------");
        results.forEach(result ->
            log.info("id={} type={} rank={} r@1={} r@3={} r@5={} mrr@5={}",
                    result.id(),
                    result.type(),
                    result.rank(),
                    result.recallAt1(),
                    result.recallAt3(),
                    result.recallAt5(),
                    result.mrrAt5()
            ));

        // 타입별 recall, mrr 평균
        List<TypeSummary> summaries = EvalReport.averageByType(results);
        log.info("------ 타입별 recall, mrr 평균 ------\n{}", EvalReport.formatSummary(summaries));

        List<TypeSummary> randomBaseline = RandomBaseline.simulate(ragEvalCases, chunkTexts, RANDOM_TRIALS, RANDOM_SEED);
        log.info("------ 질문마다 청크순서를 무작위로 섞은 후 평균 ------\n{}", EvalReport.formatSummary(randomBaseline));
        // 결과를 CSV로 저장 (build/rag-eval/)
        Path casesCsv = writeCsv("baseline-cases.csv", EvalReport.casesToCsv(results));
        writeCsv("baseline-summary.csv", EvalReport.summariesToCsv(summaries));
        writeCsv("baseline-random.csv", EvalReport.summariesToCsv(randomBaseline));
        // 질문별 CSV는 머리글 1줄 + 질문 수만큼의 줄이어야 함
        assertEquals(ragEvalCases.size() + 1, Files.readAllLines(casesCsv).size());
        // 결과 개수와 id 순서가 평가 세트와 같은지 검증
        assertEquals(answerIdx, resultIdx);
    }

    @Test
    @DisplayName("청크 크기(800/400/200)마다 다시 인덱싱해서 공통 질문만 채점하고 유형별 평균을 로그로 출력한다")
    void runChunkSizeExperiment() throws IOException {
        List<RagEvalCase> ragEvalCases = loadEvalCases();
        List<RagEvalCase> commonCases = findCommonCases(ragEvalCases);
        List<Integer> chunkCounts = new ArrayList<>();
        List<Double> randomAllMrrs = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : CHUNK_SIZE_PLAN.entrySet()) {
            reindexEvalWorld(entry.getKey(), entry.getValue());
            List<TypeSummary> randoms = RandomBaseline.simulate(commonCases, chunkTexts, RANDOM_TRIALS, RANDOM_SEED);
            List<CaseResult> results = commonCases.stream().map(result -> evaluateCase(result)).toList();
            List<TypeSummary> summaries = EvalReport.averageByType(results);
            chunkCounts.add(chunkTexts.size());
            log.info("크기 {}, 청크 수 {}, 공통 질문 수 {}", entry.getKey(), chunkTexts.size(), commonCases.size());
            for (int i = 0; i < summaries.size(); i++) {
                TypeSummary summary = summaries.get(i);
                TypeSummary random = randoms.get(i);
                if (random.name().equals("ALL")) {
                    randomAllMrrs.add(random.mrrAvg5());
                }
                assertEquals(summary.name(), random.name());
                log.info("name={} queryCount={} mrr@5={} random mrr@5={} diff={} / r@1={} random r@1={} diff={}",
                        summary.name(),
                        summary.queryCount(),
                        summary.mrrAvg5(),
                        random.mrrAvg5(),
                        summary.mrrAvg5() - random.mrrAvg5(),
                        summary.recallAvg1(),
                        random.recallAvg1(),
                        summary.recallAvg1() - random.recallAvg1());
            }
            assertEquals(commonCases.stream().map(RagEvalCase::id).toList(), results.stream().map(CaseResult::id).toList());
        }
        for (int i = 1; i < chunkCounts.size(); i++) {
            assertTrue(chunkCounts.get(i) > chunkCounts.get(i - 1));
        }
        for (int i = 1; i < randomAllMrrs.size(); i++) {
            assertTrue(randomAllMrrs.get(i) < randomAllMrrs.get(i - 1));
        }
        assertEquals(CHUNK_SIZE_PLAN.size(), randomAllMrrs.size());
    }

    @Test
    @DisplayName("문맥량(약 4000자)을 맞춰 크기별 topK(5/10/20)로 recall@맞춤K를 유형별로 출력한다")
    void runMatchedTopKExperiment() throws IOException {
        List<RagEvalCase> commonCases = findCommonCases(loadEvalCases());
        List<Integer> topKs = new ArrayList<>();
        int baselineChecked = 0;
        for (Map.Entry<Integer, Integer> entry : CHUNK_SIZE_PLAN.entrySet()) {
            reindexEvalWorld(entry.getKey(), entry.getValue());
            int k = matchedTopK(entry.getKey());
            assertTrue(k <= chunkTexts.size());
            topKs.add(k);
            List<List<String>> ranked = commonCases.stream().map(r -> rankedTextsOf(r)).toList();
            Map<String, Double> recallByType = EvalReport.averageRecallAtKByType(commonCases, ranked, k);
            log.info("크기 {}, topK {}, 청크 수 {}, 공통 질문 수 {}", entry.getKey(), k, chunkTexts.size(), commonCases.size());
            recallByType.forEach((name, recall) ->
                    log.info("name={} r@{}={}", name, k, recall));
            // 보조 지표: 첫 정답까지 읽어야 하는 글자 수와 상위 k개 안에서 못 찾은 질문 수
            HitCost cost = EvalReport.hitCost(commonCases, ranked, k);
            log.info("크기 {}, 첫 정답까지 평균 글자 수 {}, 상위 {}개 안에서 못 찾은 질문 {} / {}",
                    entry.getKey(), cost.avgChars(), k, cost.notFoundCount(), cost.queryCount());
            // 서로 다른 방식으로 구한 두 값이 어긋나지 않는지 확인 (ALL recall이 1.0이면 못 찾은 질문은 0건)
            if (recallByType.get("ALL") >= 1.0) {
                assertEquals(0, cost.notFoundCount());
            }
            // 기준(800/top5)은 기존 채점 경로의 recall@5 평균과 같아야 함 (순위 텍스트를 잘못 꺼냈는지 확인)
            if (entry.getKey() == DEFAULT_CHUNK_SIZE) {
                List<CaseResult> results = commonCases.stream().map(r -> evaluateCase(r)).toList();
                double baselineRecall5 = EvalReport.averageByType(results).getLast().recallAvg5();
                assertEquals(baselineRecall5, recallByType.get("ALL"), 1e-9);
                baselineChecked++;
            }
        }
        // 문맥량을 맞춘 topK가 크기 순서대로 5/10/20이고, 기준 비교가 실제로 한 번 실행됐는지 확인
        assertEquals(List.of(5, 10, 20), topKs);
        assertEquals(1, baselineChecked);
    }


    /* Helper Method */

    /**
     * CSV 문자열을 build/rag-eval/ 아래 파일로 저장 (같은 이름이면 덮어씀)
     * 결과를 로그에만 두면 실행이 끝난 뒤 비교하기 어려워서 파일로 남기려고 둠
     * build 아래에 두는 이유는 git에 올라가지 않고 clean으로 지울 수 있기 때문임
     *
     * @param fileName 저장할 파일 이름 (예: baseline-cases.csv)
     * @param csv      저장할 CSV 내용
     * @return 저장한 파일 경로
     * @throws IOException 폴더를 만들지 못했거나 파일을 쓰지 못한 경우
     */
    private Path writeCsv(String fileName, String csv) throws IOException {
        Path dir = Path.of("build", "rag-eval");
        Files.createDirectories(dir);
        return Files.writeString(dir.resolve(fileName), csv, StandardCharsets.UTF_8);
    }

    /**
     * 평가용 설정집(elfheim.txt)을 인자로 받은 크기로 청킹해서 반환
     * (청크 크기를 바꿔서 비교하려고 분할 설정을 인자로 뺌, 필드 갱신과 메타데이터 입히기는 호출하는 쪽에서 처리함)
     *
     * @param chunkSize         청크 크기 (토큰)
     * @param minChunkSizeChars 문장 끝에서 자르기 시작하는 최소 글자 수 (청크 크기를 줄일 때 같이 줄여야 문장 단위로 잘림)
     * @return 자른 청크 목록 (메타데이터는 아직 없음)
     * @throws IOException 설정집 파일을 읽지 못한 경우
     */
    private List<Document> splitEvalWorld(int chunkSize, int minChunkSizeChars) throws IOException {
        TokenTextSplitter textSplitter = TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .withMinChunkSizeChars(minChunkSizeChars)
                .build();

        String text;
        try (InputStream in = new ClassPathResource("rag-eval/worlds/elfheim.txt").getInputStream()) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        // 인자로 받은 크기로 청킹 (800/350이 운영 기본값)
        return textSplitter.apply(List.of(new Document(text)));
    }

    /**
     * 평가용 청크만 삭제 (sourceType, sourceId 필터로 실제 세계관 청크는 건드리지 않음)
     */
    private void deleteEvalIndex() {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        vectorStore.delete(b.and(
                        b.eq("sourceType", "WORLD_SETTING"),
                        b.eq("sourceId", EVAL_WORLD_ID.toString()))
                .build()
        );
    }

    /**
     * vector_store에서 해당 sourceId를 가진 청크 수 조회
     *
     * @param sourceId 세계관 PK (메타데이터에 문자열로 저장됨)
     * @return 청크 수
     */
    private int countBySourceId(String sourceId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM vector_store WHERE metadata->>'sourceId' = ?",
                Integer.class, sourceId
        );
        return count == null ? 0 : count;
    }

    /**
     * 평가용 worldId를 제외한 기존 청크 수 조회
     * (sourceId가 없는 행도 포함하기 위해 <>가 아닌 IS DISTINCT FROM 사용)
     *
     * @return 기존 청크 수
     */
    private int countOthers() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM vector_store WHERE metadata->>'sourceId' IS DISTINCT FROM ?",
                Integer.class, EVAL_WORLD_ID.toString()
        );
        return count == null ? 0 : count;
    }

    /**
     * 검색된 텍스트가 원본 청크 중 몇 번째인지 조회 (공백 차이는 정규화로 흡수)
     *
     * @param text 검색된 청크 텍스트
     * @return 청크 번호 (0부터), 일치하는 청크가 없으면 -1
     */
    private int chunkNumberOf(String text) {
        for (int i = 0; i < chunkTexts.size(); i++) {
            if (RetrievalMetrics.normalize(chunkTexts.get(i)).equals(RetrievalMetrics.normalize(text))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 평가 세트 JSON 값을 모두 자바코드로 역직렬화
     *
     * @return 평가세트 질문 목록
     * @throws IOException 파일 입출력 예외
     */
    private List<RagEvalCase> loadEvalCases() throws IOException {
        try (InputStream in = new ClassPathResource("rag-eval/eval-set.json").getInputStream()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return objectMapper.readValue(text, new TypeReference<List<RagEvalCase>>() {
            });
        }
    }

    /**
     * 평가세트 JSON의 정답 문구가 청크에도 있는지 없는지 구분하기 위한 헬퍼메서드
     *
     * @param ragEvalCases 평가세트
     */
    private void validateAnchorsExistInChunks(List<RagEvalCase> ragEvalCases) {
        Map<String, List<String>> broken = EvalSetValidator.findBrokenCases(ragEvalCases, chunkTexts);
        if (!broken.isEmpty()) {
            throw new IllegalStateException("어떤 청크에도 없는 정답 문구가 있음:\n" + broken);
        }
    }

    /**
     * 질문 1건을 실제로 검색해서 정답 문구의 순위와 recall(1, 3, 5)을 구하고 결과로 묶음
     * (운영 topK(5)가 아니라 청크 수만큼 요청해서 전체 순위를 받음. 6위와 아예 못 찾은 경우(0)를 구분하기 위함)
     *
     * @param ragEvalCase 평가 세트 질문 1건
     * @return 질문 id, 유형, 정답 문구가 처음 나온 순위, recall@1/3/5
     */
    private CaseResult evaluateCase(RagEvalCase ragEvalCase) {
        List<String> texts = rankedTextsOf(ragEvalCase);
        return EvalReport.scoreCase(ragEvalCase, texts);
    }

    private List<String> rankedTextsOf(RagEvalCase ragEvalCase) {
        List<Document> docs = worldSettingRetriever.retrieve(EVAL_WORLD_ID, ragEvalCase.query(), chunkTexts.size());
        // 검색이 인덱싱한 청크보다 적게 돌려주면 정답 청크가 빠져 점수가 조용히 낮아지므로 바로 실패시킴
        // (ragEval 전체 실행에서 6개 중 4개만 반환된 적이 있어 원인 조사용으로 DB에 남은 평가용 행 수를 함께 적음)
        assertEquals(chunkTexts.size(), docs.size(),
                "검색이 청크보다 적게 반환됨, DB의 평가용 행 수=" + countBySourceId(EVAL_WORLD_ID.toString()));
        return docs.stream().map(Document::getText).toList();
    }

    /**
     * 평가용 설정집을 인자로 받은 크기로 다시 청킹해서 VectorStore에 새로 넣고, chunkTexts를 그 청크로 바꿈
     * (청크 크기를 바꿔가며 비교하려고 만듦. @BeforeEach도 기본값으로 이 메서드를 호출함)
     * 헬퍼로 뺀 이유: 원래 @BeforeEach 안에만 있던 인덱싱을 크기별 실험에서도 써야 하는데, 복사해 두면 두 경로가 갈라져
     * 기준(800) 결과가 베이스라인과 어긋나도 원인을 찾기 어려워서, 한 곳에 모아 기본 경로와 실험 경로가 같게 함
     * 이전 평가용 청크를 먼저 지우므로 여러 번 불러도 청크가 중복으로 쌓이지 않음
     * splitEvalWorld와 달리 chunkTexts 필드를 갱신함: evaluateCase가 chunkTexts.size()를 topK로 쓰기 때문에,
     * 필드가 VectorStore에 들어간 청크와 달라지면 순위가 틀어짐
     *
     * @param chunkSize         청크 크기 (토큰)
     * @param minChunkSizeChars 문장 끝에서 자르기 시작하는 최소 글자 수 (청크 크기를 줄일 때 같이 줄여야 함)
     * @throws IOException 설정집 파일을 읽지 못한 경우
     */
    private void reindexEvalWorld(int chunkSize, int minChunkSizeChars) throws IOException {
        deleteEvalIndex(); // 이전 실행이 중간에 중단돼서 남은 평가용 청크가 있을 수 있어 먼저 삭제
        othersBefore = countOthers(); // 평가용 청크를 넣기 전에 기존 청크 수를 기록

        List<Document> chunks = splitEvalWorld(chunkSize, minChunkSizeChars);
        chunkTexts = chunks.stream().map(Document::getText).toList();

        // 운영 indexWorld와 같은 메타데이터 구조(sourceType, sourceId)로 저장
        List<Document> docs = chunks.stream()
                .map(c -> new Document(c.getText(), Map.of(
                        "sourceType", "WORLD_SETTING",
                        "sourceId", EVAL_WORLD_ID.toString())))
                .toList();
        vectorStore.add(docs);
        log.info("평가용 청크 인덱싱 완료: {}", docs.size());
    }

    /**
     * 비교할 모든 청크 크기(CHUNK_SIZE_PLAN)에서 정답 문구가 깨지지 않은 질문만 골라서 반환함
     * 크기마다 살아남는 질문이 다르면 서로 다른 질문의 점수를 비교하게 되므로, 측정 전에 같은 질문 집합을 먼저 확정하려고 만듦
     * 청킹만 하고 임베딩을 호출하지 않으므로 비용이 들지 않고, chunkTexts 필드와 VectorStore는 건드리지 않음
     * (모든 크기의 깨진 질문을 한꺼번에 봐야 하는 commonCases 때문에, 크기마다 재인덱싱하는 측정 단계와 분리함)
     *
     * @param ragEvalCases 평가 질문 전체 목록
     * @return 모든 크기에서 정답 문구가 살아 있는 질문 목록 (입력 순서 유지)
     * @throws IOException 설정집 파일을 읽지 못한 경우
     */
    private List<RagEvalCase> findCommonCases(List<RagEvalCase> ragEvalCases) throws IOException {
        List<Map<String, List<String>>> brokenPerSize = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : CHUNK_SIZE_PLAN.entrySet()) {
            List<Document> chunkDocs = splitEvalWorld(entry.getKey(), entry.getValue());
            List<String> splitTexts = chunkDocs.stream().map(Document::getText).toList();
            Map<String, List<String>> broken = EvalSetValidator.findBrokenCases(ragEvalCases, splitTexts);
            brokenPerSize.add(broken);
            log.info("크기 {} / 청크 {}개 / 깨진 질문 {}", entry.getKey(), splitTexts.size(), broken.keySet());
        }
        List<RagEvalCase> common = EvalSetValidator.commonCases(ragEvalCases, brokenPerSize);
        log.info("공통 질문 {}건 / 전체 {}건", common.size(), ragEvalCases.size());
        return common;
    }
}
