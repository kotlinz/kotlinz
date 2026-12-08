package com.github.kotlinz.kotlinz

import com.github.kotlinz.kotlinz.data.chain.Chain
import com.github.kotlinz.kotlinz.data.chain.ChainFilterable
import com.github.kotlinz.kotlinz.data.chain.ChainSemialign
import com.github.kotlinz.kotlinz.data.chain.chainOf
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.lazylist.LazyListFilterable
import com.github.kotlinz.kotlinz.data.lazylist.LazyListSemialign
import com.github.kotlinz.kotlinz.data.lazylist.lazyListOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.tree.Tree
import com.github.kotlinz.kotlinz.data.tree.TreeSemialign
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class AlignFilterableGuideTest : FunSpec({
    test("alignWith through Semialign instances") {
        val sumAligned = { ior: Ior<Int, Int> ->
            when (ior) {
                is Ior.Both -> ior.left + ior.right
                is Ior.Left -> ior.value
                is Ior.Right -> ior.value
            }
        }
        val chainAlign = object : ChainSemialign {}
        val lazyListAlign = object : LazyListSemialign {}
        val treeAlign = object : TreeSemialign {}

        chainAlign.alignWith(sumAligned, Chain.one(1), Chain.one(2)) shouldBe Chain.one(3)
        lazyListAlign.alignWith(sumAligned, lazyListOf(1, 4), lazyListOf(2)).toList() shouldBe listOf(3, 4)
        treeAlign.alignWith(sumAligned, Tree.leaf(1), Tree.leaf(2)) shouldBe Tree.leaf(3)
    }

    test("catMaybes through Filterable instances") {
        val chainFilter = object : ChainFilterable {}
        val lazyListFilter = object : LazyListFilterable {}

        chainFilter.catMaybes(chainOf(Maybe.Just(1), Maybe.None(), Maybe.Just(3))) shouldBe chainOf(1, 3)
        lazyListFilter.catMaybes(lazyListOf(Maybe.Just(1), Maybe.None(), Maybe.Just(3))).toList() shouldBe listOf(1, 3)
    }
})
