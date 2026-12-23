import unittest

import numpy as np

from recommendation.semantic_search import CatalogSearch


class FakeModel:
    def query_embed(self, queries):
        return iter([[1.0, 0.0] for _ in queries])


class SemanticSearchTest(unittest.TestCase):
    def test_query_ranks_snapshot_by_cosine_and_excludes_negative_scores(self):
        search = CatalogSearch(FakeModel())
        search.song_ids = np.array([7, 9, 12])
        search.vectors = np.array([[0.6, 0.8], [1.0, 0.0], [-1.0, 0.0]])
        search.refresh_at = float("inf")
        items = search.search("夜晚散步", 3)
        self.assertEqual([item["songId"] for item in items], [9, 7])
        self.assertAlmostEqual(items[0]["score"], 1.0)
        self.assertEqual(len(search.search("夜晚散步", 1)), 1)

    def test_empty_catalog_is_valid(self):
        search = CatalogSearch(FakeModel())
        search.refresh_at = float("inf")
        self.assertEqual(search.search("安静音乐", 10), [])


if __name__ == "__main__":
    unittest.main()
