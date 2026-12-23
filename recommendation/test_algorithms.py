import unittest

from recommendation.algorithms import itemcf_neighbors, semantic_document, semantic_neighbors


class RecommendationAlgorithmsTest(unittest.TestCase):
    def test_itemcf_requires_shared_listeners_and_ranks_by_cosine(self):
        rows = [
            (1, 10, 3), (1, 20, 3), (1, 30, 1),
            (2, 10, 2), (2, 20, 2),
            (3, 40, 5),
        ]
        neighbors = itemcf_neighbors(rows, top=5, minimum_support=2)
        self.assertEqual(neighbors, {10: [(20, 1.0)], 20: [(10, 1.0)]})

    def test_semantic_preserves_ids_and_excludes_zero_vectors_and_self(self):
        neighbors = semantic_neighbors([10, 20, 30, 40], [[1, 0], [1, 1], [-1, 0], [0, 0]], top=2)
        self.assertEqual([entry[0] for entry in neighbors[10]], [20])
        self.assertAlmostEqual(neighbors[10][0][1], 0.7071067, places=5)
        self.assertNotIn(40, neighbors)
        self.assertNotIn(30, neighbors)

    def test_metadata_can_add_mood_and_summary(self):
        doc = semantic_document((10, "小雨", "歌手", "安静", "专辑", "第一行\n第二行\n第三行"),
                                {"10": {"mood": "放松", "lyricSummary": "静听雨声"}})
        self.assertIn("放松", doc)
        self.assertIn("静听雨声", doc)
        self.assertNotIn("第三行", doc)


if __name__ == "__main__":
    unittest.main()
