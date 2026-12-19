# H1 一级标题

## H2 二级标题

### H3 三级标题

#### H4 四级标题

##### H5 五级标题

###### H6 六级标题

普通段落：**粗体**、*斜体*、***粗斜体***、~~删除线~~、<u>下划线</u>、<ins>插入线</ins>、H~2~O、x^2^、<sub>下标</sub>、<sup>上标</sup>。

转义字符：\*字面星号\*、\_字面下划线\_、\$字面美元\$、\\反斜杠。

- 一级无序
  - 二级无序
    - 三级无序

1. 第一项
2. 第二项
   1. 嵌套有序

- [x] 已完成任务
- [ ] 未完成任务
  - [x] 嵌套已完成

> 一级引用
>
> > 二级引用，含 *斜体*、`inline()` 与 $a^2+b^2=c^2$
> >
> > $$
> > \sum_{k=1}^{n} k = \frac{n(n+1)}{2}
> > $$

行内代码 ``alpha = beta ` gamma``、`print("**不解析**")` 与 `$not_math$`。

```python
def fib(n):
    return n if n < 2 else fib(n - 1) + fib(n - 2)
```

```javascript
const message = `Hello ${name} @ ${"world"}`;
console.log("**不解析**", message);
```

    indented code $not_math$
    second line

| 左对齐 | 居中 | 右对齐 |
| :--- | :---: | ---: |
| **粗体** | `code()` | $x_i$ |
| 普通 | ~~删除~~ | 123 |

[行内链接](https://example.com "链接标题")、[带查询链接](<https://example.org/a?b=1&c=2>)、[邮箱](mailto:someone@example.com)。

<https://example.com/autolink> 与 <someone@example.com>，以及裸链接 https://example.net/path 和裸邮箱 user@example.org。

![示例图片](https://example.com/image.png "图片标题")

<img src="https://example.com/html-image.png" alt="HTML图片">

---

脚注引用[^note]，另一个[^formula]。

[^note]: 脚注定义支持 **粗体**、`代码` 与 [链接](https://example.com/footnote)。
[^formula]: 公式脚注：$E = mc^2$。

<div>
普通 HTML 块内的文本。
</div>

<details>
<summary>折叠摘要（非交互展开）</summary>

这里是被展开的折叠正文，支持 **Markdown**。

</details>

HTML 内联：<strong>强</strong>、<em>斜</em>、<s>删</s>、<u>下</u>、<sub>2</sub>、<sup>3</sup>、<mark>高亮</mark>、<code>htmlCode()</code>、<br>换行后内容、<kbd>Ctrl</kbd>。

## 数学公式

行内 `$...$`：$E=mc^2$，根号 $\sqrt{x^2+y^2}$，希腊字母 $\alpha+\beta=\gamma$。

分隔符 \(a_n = a_{n-1} + d\) 与 $\lim_{n\to\infty} \left(1+\frac{1}{n}\right)^n = e$。

$$
\int_0^\infty e^{-x^2}\,dx = \frac{\sqrt{\pi}}{2}
$$

\[
\sum_{k=1}^{n} k = \frac{n(n+1)}{2}
\]

$$
\begin{aligned}
f(x) &= (x+1)^2 \\
     &= x^2 + 2x + 1
\end{aligned}
$$

$$
\begin{pmatrix}
a & b \\
c & d
\end{pmatrix}
\begin{vmatrix}
a & b \\
c & d
\end{vmatrix}
= ad-bc
$$

$$
f(n) =
\begin{cases}
n/2, & n \text{ even} \\
3n+1, & n \text{ odd}
\end{cases}
$$

$$
\lim_{x\to0}\frac{\sin x}{x}=1,\qquad
\frac{d}{dx}\sin x=\cos x,\qquad
\sum_{k=0}^{\infty}\frac{x^k}{k!}=e^x
$$

$$
\ce{CO2 + H2O <=> H2CO3}
$$

$$
\ce{Fe3+ + 3OH- -> Fe(OH)3}
$$

$$
\boxed{\oint_C \mathbf{F}\cdot d\mathbf{r} = \iint_S (\nabla\times\mathbf{F})\cdot d\mathbf{S}}
$$

## 综合算法描述

给定长度为 $n$ 的数组 $a$，用以下动态规划求最大子段和：

$$
dp_i = \max(a_i, dp_{i-1} + a_i), \qquad ans = \max_{1\le i\le n} dp_i
$$

时间复杂度为 $O(n)$，空间复杂度为 $O(1)$。

$$x \in \mathbb{R},\ \lambda>0,\ \hbar = \frac{h}{2\pi}$$
