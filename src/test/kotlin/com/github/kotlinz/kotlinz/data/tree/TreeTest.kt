package com.github.kotlinz.kotlinz.data.tree

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid
import com.github.kotlinz.kotlinz.law.ApplicativeLaw
import com.github.kotlinz.kotlinz.law.ComonadLaw
import com.github.kotlinz.kotlinz.law.FoldableLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.MonadLaw
import com.github.kotlinz.kotlinz.law.SemialignLaw
import com.github.kotlinz.kotlinz.law.TraversableLaw
import com.github.kotlinz.kotlinz.law.ZipLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

class TreeTest : DescribeSpec({
    describe("Tree") {
        val t = tree(1, tree(2, Tree.leaf(4)), Tree.leaf(3))
        val u = tree(10, Tree.leaf(20), Tree.leaf(30), Tree.leaf(40))
        val w = tree(100, tree(200, Tree.leaf(300)))
        val f = { x: Int -> tree(x, Tree.leaf(x * 10)) }
        val g = { x: Int -> if (x > 5) Tree.leaf(-x) else tree(x, Tree.leaf(x + 1), Tree.leaf(x + 2)) }

        context("toString") {
            it("should render a nullable leaf with an empty child list") {
                Tree.leaf<Int?>(null).toString() shouldBe "Tree(root=null, children=[])"
            }

            it("should render each occurrence of a shared branch in order") {
                val branch = tree(2, Tree.leaf(3))
                val text = "Tree(root=2, children=[Tree(root=3, children=[])])"

                tree(1, branch, Tree.leaf(4), branch).toString() shouldBe
                    "Tree(root=1, children=[$text, Tree(root=4, children=[]), $text])"
            }

            it("should render a long chain of single children") {
                val chain = (1..500).fold(Tree.leaf(0)) { child, _ -> tree(0, child) }

                chain.toString() shouldBe "Tree(root=0, children=[".repeat(501) + "])".repeat(501)
            }
        }

        context("child snapshots") {
            it("should preserve the constructor's children in order") {
                val children = mutableListOf(Tree.leaf(2), Tree.leaf(3))
                val root = Tree(1, children)

                children.add(Tree.leaf(4))
                children[0] = Tree.leaf(5)
                children.removeAt(1)

                root.flatten() shouldBe listOf(1, 2, 3)
            }

            it("should preserve the children passed to copy in order") {
                val children = mutableListOf(Tree.leaf(5), Tree.leaf(6))
                val copied = t.copy(children = children)

                children.add(Tree.leaf(7))
                children[0] = Tree.leaf(8)
                children.removeAt(1)

                copied.flatten() shouldBe listOf(1, 5, 6)
            }

            it("should reject mutation through the public children accessor") {
                shouldThrow<UnsupportedOperationException> { (t.children as MutableList)[0] = Tree.leaf(5) }
                t.flatten() shouldBe listOf(1, 2, 4, 3)
            }

            it("should stay a leaf when the input list later contains the tree itself") {
                val children = mutableListOf<Tree<Int>>()
                val root = Tree(1, children)

                children.add(root)

                root.size() shouldBe 1
                root.flatten() shouldBe listOf(1)
            }

            it("should preserve structural equality, copy defaults, and destructuring") {
                val expected = tree(1, tree(2, Tree.leaf(4)), Tree.leaf(3))
                val copied = t.copy()
                val (root, children) = copied

                copied shouldBe expected
                copied.hashCode() shouldBe expected.hashCode()
                copied.toString() shouldBe "Tree(root=1, children=[Tree(root=2, children=[Tree(root=4, children=[])]), Tree(root=3, children=[])])"
                root shouldBe 1
                children shouldBe listOf(tree(2, Tree.leaf(4)), Tree.leaf(3))
                t.copy(root = 5).flatten() shouldBe listOf(5, 2, 4, 3)
            }
        }

        context("as Functor and Applicative") {
            it("should satisfy functor laws") { FunctorLaw(object : TreeFunctor {}).assertSatisfyingFunctorLaw(t, { it + 1 }, { it * 2 }) }
            it("should satisfy applicative laws") {
                val fs = tree({ x: Int -> x + 1 }, Tree.leaf { x: Int -> x * 2 })
                val gs = tree({ x: Int -> x - 1 }, Tree.leaf { x: Int -> x * 3 })
                ApplicativeLaw(object : TreeApplicative {}).assertSatisfyingApplicativeLaw(t, 1, fs, gs, { x: Int -> x * 3 })
            }
            it("should map every node") { (t fmap { it * 2 }) shouldBe tree(2, tree(4, Tree.leaf(8)), Tree.leaf(6)) }
            it("should place mapped value children before child function results") {
                (tree(1, Tree.leaf(2)) ap tree({ x: Int -> x + 1 }, Tree.leaf { x: Int -> x * 10 })) shouldBe
                        tree(2, Tree.leaf(3), tree(10, Tree.leaf(20)))
            }
        }

        context("as Monad") {
            val monad = object : TreeMonad {}
            val law = MonadLaw(monad)
            it("should agree with bind and fmap when both trees have children") {
                val fs = tree({ x: Int -> x + 1 }, Tree.leaf { x: Int -> x * 10 })
                val xs = tree(1, Tree.leaf(2))

                monad.ap(fs, xs) shouldBe monad.bind({ function -> monad.fmap(function, xs) }, fs)
            }
            it("should satisfy left identity") { law.leftIdentity(1, f).shouldBeTrue() }
            it("should satisfy right identity") { law.rightIdentity(t).shouldBeTrue() }
            it("should satisfy associativity") { law.associativity(t, f, g).shouldBeTrue() }
            it("should graft trees") { (tree(1, Tree.leaf(2)) bind f) shouldBe tree(1, Tree.leaf(10), tree(2, Tree.leaf(20))) }
            it("should flatten with join") { Tree.join(Tree.leaf(tree(1, Tree.leaf(2)))) shouldBe tree(1, Tree.leaf(2)) }
            it("should preserve shared children at every level when joining") {
                val inner: K1<Tree.T, Int> = Tree.leaf(1)
                val outer = (1..24).fold(Tree.leaf(inner)) { child, _ -> tree(inner, child, child) }

                var joined = Tree.join(outer)
                joined.size() shouldBe 33_554_431
                repeat(24) {
                    joined.children.size shouldBe 2
                    (joined.children[0] === joined.children[1]).shouldBeTrue()
                    joined = joined.children[0]
                }
                joined shouldBe Tree.leaf(1)
            }
            it("should graft inner children first and reuse shared descendants across branches") {
                val shared = Tree.leaf<K1<Tree.T, Int>>(Tree.leaf(5))
                val left = tree(Tree.leaf(3), shared)
                val right = tree(Tree.leaf(4), shared)
                val outer = tree(tree(1, Tree.leaf(2)), left, right, left.copy())

                val joined = Tree.join(outer)
                joined.flatten() shouldBe listOf(1, 2, 3, 5, 4, 5, 3, 5)
                (joined.children[1] !== joined.children[3]).shouldBeTrue()
                (joined.children[1].children.single() === joined.children[2].children.single()).shouldBeTrue()
            }
            it("should replay fx for every node") {
                Tree.fx { tree(1, Tree.leaf(2)).bind() * 10 } shouldBe tree(10, Tree.leaf(20))
            }
        }

        context("as Foldable and Traversable") {
            val maybe = object : MaybeApplicative {}
            val positive = { x: Int -> if (x > 0) Maybe.Just(x) else Maybe.None<Int>() }

            it("should satisfy foldable laws") { FoldableLaw(object : TreeFoldable {}).assertSatisfyingFoldableLaw(t) }
            it("should satisfy traversable laws") { TraversableLaw(object : TreeTraversable {}).assertSatisfyingTraversableLaw(t, positive) { listKOf(it, -it) } }
            it("should fold left in pre-order and right in reverse pre-order") {
                val leftCalls = mutableListOf<Int>()
                val rightCalls = mutableListOf<Int>()

                t.foldl("seed") { acc, x ->
                    leftCalls.add(x)
                    "($acc+$x)"
                } shouldBe "((((seed+1)+2)+4)+3)"
                t.foldr("seed") { x, acc ->
                    rightCalls.add(x)
                    "($x+$acc)"
                } shouldBe "(1+(2+(4+(3+seed))))"

                leftCalls shouldBe listOf(1, 2, 4, 3)
                rightCalls shouldBe listOf(3, 4, 2, 1)
                t.foldMap(SumMonoid::class.java) { SumMonoid(it) } shouldBe SumMonoid(10)
            }
            it("should fold a wide tree without converting it to a list") {
                val foldable = object : TreeFoldable {
                    override fun <A> toList(v: K1<Tree.T, A>): List<A> =
                        error("Folding should not call toList")
                }
                val wide = Tree(1, List(10_000) { Tree.leaf(1) })

                foldable.foldl(0, Int::plus, wide) shouldBe 10_001
                foldable.foldr(0, Int::plus, wide) shouldBe 10_001
            }
            it("should traverse") {
                t.traverse(maybe, positive) shouldBe Maybe.Just(t)
                tree(1, Tree.leaf(-1)).traverse(maybe, positive) shouldBe Maybe.None()
                Tree.sequence(maybe, tree(Maybe.Just(1), Tree.leaf(Maybe.Just(2)))) shouldBe Maybe.Just(tree(1, Tree.leaf(2)))
            }
        }

        context("as Comonad") {
            it("should satisfy laws") {
                ComonadLaw(object : TreeComonad {}).assertSatisfyingComonadLaw(t)
                ComonadLaw(object : TreeComonad {}).assertSatisfyingComonadLaw(Tree.leaf(1))
            }
            it("should extract the root") { t.extract() shouldBe 1 }
            it("should extend over subtrees") { t.extend { Tree.narrow(it).flatten().sum() } shouldBe tree(10, tree(6, Tree.leaf(4)), Tree.leaf(3)) }
            it("should match mapping over duplicate for leaves and branching trees") {
                val values = { subtree: K1<Tree.T, Int> -> Tree.narrow(subtree).flatten() }
                listOf(Tree.leaf(1), t).forEach { input ->
                    input.extend(values) shouldBe input.duplicate().fmap(values)
                }
            }
            it("should visit each original subtree once in pre-order without calling duplicate") {
                val comonad = object : TreeComonad {
                    override fun <A> duplicate(v: K1<Tree.T, A>): Tree<K1<Tree.T, A>> = error("Unexpected duplicate")
                }
                val visited = mutableListOf<Tree<Int>>()
                comonad.extend({ Tree.narrow(it).also(visited::add).root }, t) shouldBe t

                val expected = listOf(t, t.children[0], t.children[0].children[0], t.children[1])
                visited.size shouldBe expected.size
                visited.zip(expected).forEach { (actual, original) -> (actual === original).shouldBeTrue() }
            }
        }

        context("as Semialign and Zip") {
            it("should satisfy semialign laws") { SemialignLaw(object : TreeSemialign {}).assertSatisfyingSemialignLaw(t, u, w, { it + 1 }, { it * 2 }) }
            it("should satisfy zip laws") { ZipLaw(object : TreeZip {}).assertSatisfyingZipLaw(t, u, w) }
            it("should align and zip by position") {
                (tree(1, Tree.leaf(2)) align tree("a", Tree.leaf("b"), Tree.leaf("c"))) shouldBe
                        tree(Ior.both(1, "a"), Tree.leaf(Ior.both(2, "b")), Tree.leaf(Ior.right("c")))
                (t zip u) shouldBe tree(Pair(1, 10), Tree.leaf(Pair(2, 20)), Tree.leaf(Pair(3, 30)))
            }
        }

        context("size and Foldable.length") {
            val foldable = object : TreeFoldable {}
            val maxSizeTree = (1..30).fold(Tree.leaf(0)) { subtree, _ -> tree(0, subtree, subtree) }

            it("should count all nodes through Foldable.length") {
                foldable.length(t) shouldBe 4
            }
            it("should count each occurrence of a shared subtree up to Int.MAX_VALUE") {
                maxSizeTree.size() shouldBe Int.MAX_VALUE
                foldable.length(maxSizeTree) shouldBe Int.MAX_VALUE
            }
            it("should detect overflow when adding child sizes") {
                shouldThrow<ArithmeticException> { tree(0, maxSizeTree, Tree.leaf(0)).size() }
            }
            it("should detect overflow when counting the root") {
                shouldThrow<ArithmeticException> { tree(0, maxSizeTree).size() }
                shouldThrow<ArithmeticException> { foldable.length(tree(0, maxSizeTree)) }
            }
        }

        context("helpers") {
            it("should flatten, list levels and count nodes") {
                t.flatten() shouldBe listOf(1, 2, 4, 3)
                t.levels() shouldBe listOf(listOf(1), listOf(2, 3), listOf(4))
                t.size() shouldBe 4
            }
            it("should unfold a tree") {
                Tree.unfoldTree(1) { n -> Pair(n, if (n < 3) listOf(n * 2, n * 2 + 1) else listOf()) } shouldBe
                        tree(1, tree(2, Tree.leaf(4), Tree.leaf(5)), Tree.leaf(3))
            }
        }
    }
})
