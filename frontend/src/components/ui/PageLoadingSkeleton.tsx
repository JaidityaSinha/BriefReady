import Skeleton from "./Skeleton";
import "./PageLoadingSkeleton.css";

interface PageLoadingSkeletonProps {
    label?: string;
    fullScreen?: boolean;
}

function PageLoadingSkeleton({
    label = "Loading page",
    fullScreen = false,
}: PageLoadingSkeletonProps) {
    return (
        <div
            className={`page-loading-skeleton${fullScreen ? " page-loading-skeleton--fullscreen" : ""}`}
            role="status"
            aria-label={label}
        >
            <header className="page-loading-skeleton__header">
                <div>
                    <Skeleton width={112} height={9} />
                    <Skeleton className="page-loading-skeleton__title" width="42%" height={27} />
                    <Skeleton width="66%" height={11} />
                </div>
                <Skeleton className="page-loading-skeleton__control" width={150} height={38} />
            </header>
            <div className="page-loading-skeleton__body">
                <section className="page-loading-skeleton__main">
                    <div className="page-loading-skeleton__metrics">
                        {[0, 1, 2].map((item) => (
                            <div className="page-loading-skeleton__metric" key={item}>
                                <Skeleton width="52%" height={9} />
                                <Skeleton width="30%" height={21} />
                            </div>
                        ))}
                    </div>
                    <div className="page-loading-skeleton__panel">
                        <Skeleton width="34%" height={15} />
                        <Skeleton width="58%" height={10} />
                        {[0, 1, 2].map((item) => (
                            <div className="page-loading-skeleton__row" key={item}>
                                <Skeleton width={34} height={34} />
                                <div>
                                    <Skeleton width="48%" height={11} />
                                    <Skeleton width="72%" height={9} />
                                </div>
                            </div>
                        ))}
                    </div>
                </section>
                <aside className="page-loading-skeleton__side">
                    <Skeleton width="45%" height={14} />
                    <Skeleton width="82%" height={10} />
                    <Skeleton width="100%" height={76} />
                    <Skeleton width="68%" height={10} />
                    <Skeleton width="92%" height={10} />
                </aside>
            </div>
        </div>
    );
}

export default PageLoadingSkeleton;